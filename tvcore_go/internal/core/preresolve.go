package core

import (
	"context"
	"io"
	"maps"
	"net/http"
	"slices"
	"strings"
	"sync"
	"time"

	"douyin/internal/hg"
	"douyin/internal/netproxy"
)

const (
	defaultPreResolveMaxEntries = 16
	defaultPreResolveTTL        = 3 * time.Minute
	preResolveProbeTimeout      = 2 * time.Second
)

// PreResolveRequest asks the core to pre-resolve the next short-video item's
// playback URL (and optional tiny HEAD metadata probe) without allocating a
// media decoder or buffering media bytes.
type PreResolveRequest struct {
	Source       Mode   `json:"source"`
	ID           string `json:"id"`
	EpisodeIndex int    `json:"episodeIndex,omitempty"`
	EpisodeID    string `json:"episodeId,omitempty"`
	Quality      string `json:"quality,omitempty"`
	Probe        bool   `json:"probe,omitempty"`
}

// PreResolveEntry is one bounded in-memory pre-resolved playback URL entry.
type PreResolveEntry struct {
	Source        Mode              `json:"source"`
	ID            string            `json:"id"`
	EpisodeID     string            `json:"episodeId,omitempty"`
	Quality       string            `json:"quality,omitempty"`
	PlayURL       string            `json:"playUrl"`
	StreamType    string            `json:"streamType"`
	Headers       map[string]string `json:"headers,omitempty"`
	ContentType   string            `json:"contentType,omitempty"`
	ContentLength int64             `json:"contentLength,omitempty"`
	StatusCode    int               `json:"statusCode,omitempty"`
	Cached        bool              `json:"cached"`
	ResolvedAt    time.Time         `json:"resolvedAt"`
	ExpiresAt     time.Time         `json:"expiresAt"`

	// hgPlayback keeps the resolved Hongguo playback metadata (no media buffer)
	// so Play() can skip a duplicate ResolvePlayback round-trip while fresh.
	hgPlayback *hg.Playback
}

type preResolveCache struct {
	mu         sync.Mutex
	maxEntries int
	ttl        time.Duration
	now        func() time.Time
	items      map[string]PreResolveEntry
	order      []string // oldest first
}

func newPreResolveCache(maxEntries int, ttl time.Duration) *preResolveCache {
	if maxEntries <= 0 {
		maxEntries = defaultPreResolveMaxEntries
	}
	if ttl <= 0 {
		ttl = defaultPreResolveTTL
	}
	return &preResolveCache{
		maxEntries: maxEntries,
		ttl:        ttl,
		now:        time.Now,
		items:      map[string]PreResolveEntry{},
	}
}

func preResolveKey(source Mode, id, episodeID, quality string) string {
	return string(source) + "|" + strings.TrimSpace(id) + "|" + strings.TrimSpace(episodeID) + "|" + strings.TrimSpace(quality)
}

func (c *preResolveCache) Get(key string) (PreResolveEntry, bool) {
	if c == nil || key == "" {
		return PreResolveEntry{}, false
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	e, ok := c.items[key]
	if !ok {
		return PreResolveEntry{}, false
	}
	now := c.now()
	if !e.ExpiresAt.IsZero() && !now.Before(e.ExpiresAt) {
		delete(c.items, key)
		if idx := slices.Index(c.order, key); idx >= 0 {
			c.order = slices.Delete(c.order, idx, idx+1)
		}
		return PreResolveEntry{}, false
	}
	c.touchLocked(key)
	e.Headers = maps.Clone(e.Headers)
	e.Cached = true
	return e, true
}

func (c *preResolveCache) Put(key string, entry PreResolveEntry) PreResolveEntry {
	if c == nil || key == "" {
		return entry
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	now := c.now()
	if entry.ResolvedAt.IsZero() {
		entry.ResolvedAt = now
	}
	if entry.ExpiresAt.IsZero() {
		entry.ExpiresAt = entry.ResolvedAt.Add(c.ttl)
	}
	entry.Headers = maps.Clone(entry.Headers)
	c.evictExpiredLocked(now)
	c.items[key] = entry
	c.touchLocked(key)
	for len(c.order) > c.maxEntries {
		oldest := c.order[0]
		c.order = c.order[1:]
		delete(c.items, oldest)
	}
	return entry
}

func (c *preResolveCache) touchLocked(key string) {
	if idx := slices.Index(c.order, key); idx >= 0 {
		c.order = slices.Delete(c.order, idx, idx+1)
	}
	c.order = append(c.order, key)
}

func (c *preResolveCache) evictExpiredLocked(now time.Time) {
	kept := c.order[:0]
	for _, k := range c.order {
		e, ok := c.items[k]
		if !ok || (!e.ExpiresAt.IsZero() && !now.Before(e.ExpiresAt)) {
			delete(c.items, k)
			continue
		}
		kept = append(kept, k)
	}
	c.order = kept
}

func (c *preResolveCache) Clear() {
	if c == nil {
		return
	}
	c.mu.Lock()
	clear(c.items)
	c.order = nil
	c.mu.Unlock()
}

func (c *preResolveCache) Len() int {
	if c == nil {
		return 0
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	c.evictExpiredLocked(c.now())
	return len(c.items)
}

// probeHeadMetadata issues a tiny HEAD request (discarding at most 512 bytes)
// to warm the CDN connection and read Content-Type / Content-Length without
// pulling any media payload into memory.
func probeHeadMetadata(ctx context.Context, rawURL string, headers map[string]string, client *http.Client) (contentType string, contentLength int64, statusCode int) {
	if strings.TrimSpace(rawURL) == "" {
		return "", 0, 0
	}
	pctx, cancel := context.WithTimeout(ctx, preResolveProbeTimeout)
	defer cancel()
	req, err := http.NewRequestWithContext(pctx, http.MethodHead, rawURL, nil)
	if err != nil {
		return "", 0, 0
	}
	for k, v := range headers {
		req.Header.Set(k, v)
	}
	if client == nil {
		client = &http.Client{Transport: netproxy.SharedDirectTransport(), Timeout: preResolveProbeTimeout}
	}
	resp, err := client.Do(req)
	if err != nil {
		return "", 0, 0
	}
	defer resp.Body.Close()
	_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 512))
	return resp.Header.Get("Content-Type"), resp.ContentLength, resp.StatusCode
}
