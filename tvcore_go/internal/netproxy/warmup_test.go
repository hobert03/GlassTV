package netproxy

import (
	"context"
	"net/http"
	"net/http/httptest"
	"sync/atomic"
	"testing"
	"time"
)

func TestSharedDirectTransportConfig(t *testing.T) {
	tr1 := SharedDirectTransport()
	tr2 := SharedDirectTransport()
	if tr1 == nil || tr1 != tr2 {
		t.Fatalf("SharedDirectTransport should return a non-nil singleton")
	}
	if !tr1.ForceAttemptHTTP2 {
		t.Fatalf("ForceAttemptHTTP2 should be enabled")
	}
	if tr1.MaxIdleConnsPerHost < 8 {
		t.Fatalf("MaxIdleConnsPerHost = %d, want >= 8", tr1.MaxIdleConnsPerHost)
	}
	if tr1.IdleConnTimeout <= 0 {
		t.Fatalf("IdleConnTimeout should be > 0")
	}
}

func TestWarmupHostsAndAsync(t *testing.T) {
	var headCount atomic.Int32
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodHead {
			headCount.Add(1)
		}
		w.WriteHeader(http.StatusOK)
	}))
	defer srv.Close()

	tr := &http.Transport{ForceAttemptHTTP2: true, MaxIdleConnsPerHost: 4}
	res := WarmupHosts(context.Background(), tr, []string{srv.URL + "/a", srv.URL + "/a", srv.URL + "/b"})
	if len(res) != 2 {
		t.Fatalf("len(res) = %d, want 2 deduplicated URLs", len(res))
	}
	for _, r := range res {
		if !r.OK || r.StatusCode != http.StatusOK {
			t.Fatalf("unexpected warmup result: %+v", r)
		}
	}
	if got := headCount.Load(); got != 2 {
		t.Fatalf("HEAD count = %d, want 2", got)
	}

	WarmupAsync(tr, []string{srv.URL + "/async"})
	deadline := time.Now().Add(2 * time.Second)
	for time.Now().Before(deadline) {
		if headCount.Load() >= 3 {
			return
		}
		time.Sleep(20 * time.Millisecond)
	}
	t.Fatalf("WarmupAsync did not issue background HEAD request in time (count=%d)", headCount.Load())
}
