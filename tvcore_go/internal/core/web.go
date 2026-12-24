package core

import (
	"context"
	"encoding/json"
	"strings"
	"time"
)

const webEvalTimeout = 20 * time.Second

// bridgeEval runs js, the body of an async function, in the TV's WebView at
// pageURL. The script the app evaluates resolves to the JSON of what the
// body returns; the app awaits it and answers it as result.value. A blank
// page is an empty document at pageURL's origin, fetched from nowhere: the
// WebView reaches the network without the proxy the core uses (#142).
func bridgeEval(ctx context.Context, b *bridge, pageURL, js string, blank bool) (WebResult, error) {
	wrapped := "(async () => { " + js + "\n})().then(v => JSON.stringify(v === undefined ? null : v))"
	timeout := webEvalTimeout
	if dl, ok := ctx.Deadline(); ok {
		timeout = time.Until(dl)
	}
	params := map[string]any{
		"url": pageURL, "js": wrapped, "timeoutMs": timeout.Milliseconds(), "blank": blank,
	}
	raw, err := b.Call(ctx, "webview.eval", params)
	if err != nil {
		return WebResult{}, err
	}
	var res struct {
		Value   json.RawMessage `json:"value"`
		Cookies json.RawMessage `json:"cookies"`
	}
	if err := json.Unmarshal(raw, &res); err != nil {
		return WebResult{}, err
	}
	return WebResult{
		Value:   unquoteJSON(res.Value),
		Cookies: parseBridgeCookies(res.Cookies, pageURL),
	}, nil
}

// unquoteJSON reads a value the app may have answered as the JSON text
// itself or as a string holding it.
func unquoteJSON(v json.RawMessage) []byte {
	var s string
	if json.Unmarshal(v, &s) == nil {
		return []byte(s)
	}
	return v
}

// parseBridgeCookies reads the page's cookies as objects or as a Cookie
// header ("a=1; b=2"), which is all Android's CookieManager gives.
func parseBridgeCookies(raw json.RawMessage, pageURL string) []webCookie {
	if len(raw) == 0 {
		return nil
	}
	var cs []webCookie
	if json.Unmarshal(raw, &cs) == nil {
		return cs
	}
	var header string
	if json.Unmarshal(raw, &header) != nil {
		var list []string
		if json.Unmarshal(raw, &list) != nil {
			return nil
		}
		header = strings.Join(list, "; ")
	}
	domain := ""
	if strings.Contains(pageURL, "youtube.com") {
		domain = ".youtube.com"
	}
	for _, part := range strings.Split(header, ";") {
		k, v, ok := strings.Cut(strings.TrimSpace(part), "=")
		if ok && k != "" {
			cs = append(cs, webCookie{Name: k, Value: v, Domain: domain, Path: "/"})
		}
	}
	return cs
}
