package netproxy

import (
	"context"
	"io"
	"net"
	"net/http"
	"strings"
	"sync"
	"time"
)

var (
	sharedDirectOnce sync.Once
	sharedDirectTr   *http.Transport
)

// SharedDirectTransport returns a process-wide HTTP/2-capable direct
// http.Transport tuned for low-memory TV boxes (keep-alive connection reuse,
// bounded idle pool per host). Douyin, Hongguo, and warmup share this pool so
// pre-warmed TLS/HTTP2 handshakes are reused immediately by media/API requests.
func SharedDirectTransport() *http.Transport {
	sharedDirectOnce.Do(func() {
		dialer := &net.Dialer{
			Timeout:   10 * time.Second,
			KeepAlive: 30 * time.Second,
		}
		sharedDirectTr = &http.Transport{
			Proxy: nil,
			DialContext: func(ctx context.Context, network, addr string) (net.Conn, error) {
				if network == "tcp" {
					if conn, err := dialer.DialContext(ctx, "tcp4", addr); err == nil {
						return conn, nil
					}
				}
				return dialer.DialContext(ctx, network, addr)
			},
			ForceAttemptHTTP2:     true,
			TLSHandshakeTimeout:   8 * time.Second,
			ResponseHeaderTimeout: 25 * time.Second,
			ExpectContinueTimeout: 1 * time.Second,
			MaxIdleConns:          64,
			MaxIdleConnsPerHost:   16,
			MaxConnsPerHost:       32,
			IdleConnTimeout:       90 * time.Second,
		}
	})
	return sharedDirectTr
}

// DefaultWarmupTargets maps platform keys to lightweight handshake endpoints
// used by POST /api/warmup to pre-establish DNS + TLS + HTTP/2 keep-alive
// connections without downloading media payloads.
var DefaultWarmupTargets = map[string][]string{
	"douyin": {
		"https://www.douyin.com/",
		"https://live.douyin.com/",
	},
	"hongguo": {
		"https://api5-normal-lf.fqnovel.com/",
		"https://reading.snssdk.com/",
	},
}

// WarmupHostResult captures the outcome of a single lightweight pre-handshake.
type WarmupHostResult struct {
	URL        string `json:"url"`
	OK         bool   `json:"ok"`
	StatusCode int    `json:"statusCode,omitempty"`
	Proto      string `json:"proto,omitempty"`
	ElapsedMs  int64  `json:"elapsedMs"`
	Error      string `json:"error,omitempty"`
}

// WarmupHosts performs concurrent lightweight HEAD requests with a short
// timeout to warm DNS, TCP, TLS, and HTTP/2 connections in tr without
// buffering response bodies.
func WarmupHosts(ctx context.Context, tr *http.Transport, urls []string) []WarmupHostResult {
	if tr == nil {
		tr = SharedDirectTransport()
	}
	clean := make([]string, 0, len(urls))
	seen := make(map[string]bool, len(urls))
	for _, raw := range urls {
		u := strings.TrimSpace(raw)
		if u == "" || seen[u] {
			continue
		}
		seen[u] = true
		clean = append(clean, u)
	}
	if len(clean) == 0 {
		return nil
	}

	client := &http.Client{
		Transport: tr,
		Timeout:   4 * time.Second,
		CheckRedirect: func(*http.Request, []*http.Request) error {
			return http.ErrUseLastResponse
		},
	}

	results := make([]WarmupHostResult, len(clean))
	var wg sync.WaitGroup
	for i, target := range clean {
		wg.Add(1)
		go func(idx int, u string) {
			defer wg.Done()
			start := time.Now()
			reqCtx, cancel := context.WithTimeout(ctx, 3500*time.Millisecond)
			defer cancel()
			req, err := http.NewRequestWithContext(reqCtx, http.MethodHead, u, nil)
			if err != nil {
				results[idx] = WarmupHostResult{URL: u, ElapsedMs: time.Since(start).Milliseconds(), Error: err.Error()}
				return
			}
			req.Header.Set("User-Agent", "Mozilla/5.0 (Linux; Android TV) AppleWebKit/537.36 Chrome/130.0.0.0 Safari/537.36")
			resp, err := client.Do(req)
			if err != nil {
				results[idx] = WarmupHostResult{URL: u, ElapsedMs: time.Since(start).Milliseconds(), Error: err.Error()}
				return
			}
			_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 512))
			resp.Body.Close()
			results[idx] = WarmupHostResult{
				URL:        u,
				OK:         true,
				StatusCode: resp.StatusCode,
				Proto:      resp.Proto,
				ElapsedMs:  time.Since(start).Milliseconds(),
			}
		}(i, target)
	}
	wg.Wait()
	return results
}

// WarmupAsync triggers WarmupHosts on a detached background goroutine so the
// caller returns immediately without blocking playback or UI requests.
func WarmupAsync(tr *http.Transport, urls []string) {
	if len(urls) == 0 {
		return
	}
	cp := append([]string(nil), urls...)
	go func() {
		ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
		defer cancel()
		_ = WarmupHosts(ctx, tr, cp)
	}()
}
