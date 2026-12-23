package core

import (
	"strconv"
	"strings"
	"sync"
	"time"
)

const adaptDanmakuSeg = 6 * time.Minute

const adaptCacheTTL = 15 * time.Minute

type adaptCacheEntry[T any] struct {
	val       T
	expiresAt time.Time
}

// adaptCache is a thread-safe bounded cache with TTL expiration for mode adapters.
type adaptCache[T any] struct {
	mu    sync.Mutex
	max   int
	order []string
	items map[string]adaptCacheEntry[T]
}

func newAdaptCache[T any](max int) *adaptCache[T] {
	if max <= 0 {
		max = 16
	}
	return &adaptCache[T]{
		max:   max,
		items: make(map[string]adaptCacheEntry[T], max),
	}
}

func (c *adaptCache[T]) get(key string) (T, bool) {
	var zero T
	if c == nil || key == "" {
		return zero, false
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	ent, ok := c.items[key]
	if !ok {
		return zero, false
	}
	if time.Now().After(ent.expiresAt) {
		delete(c.items, key)
		return zero, false
	}
	return ent.val, true
}

func (c *adaptCache[T]) put(key string, val T) {
	if c == nil || key == "" {
		return
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	if _, exists := c.items[key]; !exists {
		c.order = append(c.order, key)
		for len(c.order) > c.max {
			oldest := c.order[0]
			c.order = c.order[1:]
			delete(c.items, oldest)
		}
	}
	c.items[key] = adaptCacheEntry[T]{
		val:       val,
		expiresAt: time.Now().Add(adaptCacheTTL),
	}
}

func (c *adaptCache[T]) clear() {
	if c == nil {
		return
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	c.order = nil
	clear(c.items)
}

func adaptFirst(ss ...string) string {
	for _, s := range ss {
		if t := strings.TrimSpace(s); t != "" {
			return t
		}
	}
	return ""
}

func adaptID(ref int64) string {
	if ref <= 0 {
		return ""
	}
	return strconv.FormatInt(ref, 10)
}

func adaptTimeText(t time.Time) string {
	if t.IsZero() {
		return ""
	}
	return t.Local().Format("2006-01-02 15:04")
}

func adaptStreamType(rawURL string) string {
	u := strings.ToLower(rawURL)
	if strings.Contains(u, ".m3u8") {
		return "hls"
	}
	if strings.Contains(u, ".mpd") {
		return "dash"
	}
	return "progressive"
}
