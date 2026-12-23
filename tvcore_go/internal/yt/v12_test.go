package yt

import (
	"context"
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strings"
	"sync"
	"testing"
)

const testSchemeHost = "http" + "://localhost"

func TestLocaleMappingAndEnv(t *testing.T) {
	cases := []struct {
		input      string
		wantCode   string
		wantHL     string
		wantGL     string
		wantAccept string
		wantTLang  string
	}{
		{"zh-HK", LocaleZhHK, "zh-HK", "HK", "zh-HK,zh-TW;q=0.9,en;q=0.8", "zh-Hant"},
		{"zh_hk", LocaleZhHK, "zh-HK", "HK", "zh-HK,zh-TW;q=0.9,en;q=0.8", "zh-Hant"},
		{"zh-TW", LocaleZhTW, "zh-TW", "TW", "zh-TW,zh-HK;q=0.9,en;q=0.8", "zh-Hant"},
		{"zh-CN", LocaleZhCN, "zh-CN", "HK", "zh-CN,zh;q=0.9,en;q=0.8", "zh-Hans"},
		{"en", LocaleEn, "en", "US", "en-US,en;q=0.9", "en"},
		{"en-US", LocaleEn, "en", "US", "en-US,en;q=0.9", "en"},
	}
	for _, tc := range cases {
		prof, ok := ParseLocale(tc.input)
		if !ok {
			t.Fatalf("ParseLocale(%q) = ok=false, want true", tc.input)
		}
		if prof.Code != tc.wantCode || prof.HL != tc.wantHL || prof.GL != tc.wantGL ||
			prof.AcceptLanguage != tc.wantAccept || prof.SubtitleTargetLang != tc.wantTLang {
			t.Fatalf("ParseLocale(%q) = %+v", tc.input, prof)
		}
	}
	if _, ok := ParseLocale("fr-FR"); ok {
		t.Fatalf("ParseLocale(fr-FR) should be unsupported")
	}
	if def := ResolveLocale(""); def.Code != LocaleZhHK {
		t.Fatalf("ResolveLocale(\"\") = %s, want %s", def.Code, LocaleZhHK)
	}

	t.Setenv("GLASSTV_LOCALE", "zh-TW")
	if got := EnvLocale(); got != LocaleZhTW {
		t.Fatalf("EnvLocale() with GLASSTV_LOCALE=zh-TW = %q, want zh-TW", got)
	}
}

func TestLocaleAppliedToInnerTubeAndHotReload(t *testing.T) {
	var (
		mu         sync.Mutex
		lastAccept string
		lastHL     string
		lastGL     string
	)
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		var payload struct {
			Context struct {
				Client struct {
					HL string `json:"hl"`
					GL string `json:"gl"`
				} `json:"client"`
			} `json:"context"`
		}
		_ = json.Unmarshal(body, &payload)
		mu.Lock()
		lastAccept = r.Header.Get("Accept-Language")
		lastHL = payload.Context.Client.HL
		lastGL = payload.Context.Client.GL
		mu.Unlock()
		w.Header().Set("Content-Type", "application/json")
		_, _ = w.Write([]byte(`{"contents":{}}`))
	}))
	defer srv.Close()

	c := New(Config{BaseURL: srv.URL, HTTPClient: srv.Client()})
	if got := c.Locale().Code; got != LocaleZhHK {
		t.Fatalf("default locale = %q, want zh-HK", got)
	}

	if _, err := c.Home(context.Background(), ""); err != nil {
		t.Fatalf("Home(zh-HK): %v", err)
	}
	mu.Lock()
	if lastHL != "zh-HK" || lastGL != "HK" || lastAccept != "zh-HK,zh-TW;q=0.9,en;q=0.8" {
		t.Fatalf("zh-HK request got hl=%q gl=%q accept=%q", lastHL, lastGL, lastAccept)
	}
	mu.Unlock()

	if _, err := c.SetLocale("en"); err != nil {
		t.Fatalf("SetLocale(en): %v", err)
	}
	if _, err := c.Home(context.Background(), ""); err != nil {
		t.Fatalf("Home(en): %v", err)
	}
	mu.Lock()
	if lastHL != "en" || lastGL != "US" || lastAccept != "en-US,en;q=0.9" {
		t.Fatalf("en request got hl=%q gl=%q accept=%q", lastHL, lastGL, lastAccept)
	}
	mu.Unlock()

	if _, err := c.SetLocale("xx-YY"); err == nil {
		t.Fatalf("SetLocale(xx-YY) expected error")
	}
}

func TestAccountMenuAvatarAndMembershipTier(t *testing.T) {
	menuPremiumLite := map[string]any{
		"actions": []any{
			map[string]any{
				"openPopupAction": map[string]any{
					"popup": map[string]any{
						"multiPageMenuRenderer": map[string]any{
							"header": map[string]any{
								"activeAccountHeaderRenderer": map[string]any{
									"accountName":   map[string]any{"simpleText": "Hobert"},
									"channelHandle": map[string]any{"simpleText": "@hobert03"},
									"accountPhoto": map[string]any{
										"thumbnails": []any{
											map[string]any{"url": testSchemeHost + "/avatar-s48", "width": 48, "height": 48},
											map[string]any{"url": testSchemeHost + "/avatar-s88", "width": 88, "height": 88},
											map[string]any{"url": testSchemeHost + "/avatar-s800", "width": 800, "height": 800},
										},
									},
								},
							},
							"sections": []any{
								map[string]any{
									"multiPageMenuSectionRenderer": map[string]any{
										"items": []any{
											map[string]any{
												"compactLinkRenderer": map[string]any{
													"title": map[string]any{"simpleText": "Your Premium Lite benefits"},
												},
											},
										},
									},
								},
							},
						},
					},
				},
			},
		},
	}

	acc := parseAccountFromDoc(menuPremiumLite)
	if acc.Name != "Hobert" || acc.Handle != "@hobert03" {
		t.Fatalf("parsed account = %+v", acc)
	}
	if acc.Avatar != testSchemeHost+"/avatar-s88" {
		t.Fatalf("avatar = %q, want s88 small circular thumbnail", acc.Avatar)
	}
	if acc.MembershipTier != MembershipPremiumLite {
		t.Fatalf("membershipTier = %q, want %q", acc.MembershipTier, MembershipPremiumLite)
	}

	menuPremium := map[string]any{
		"topbar": map[string]any{
			"desktopTopbarRenderer": map[string]any{
				"logo": map[string]any{
					"topbarLogoRenderer": map[string]any{
						"iconImage": map[string]any{"iconType": "YOUTUBE_PREMIUM_LOGO"},
					},
				},
			},
		},
	}
	if tier := detectMembershipTier(menuPremium); tier != MembershipPremium {
		t.Fatalf("premium logo tier = %q, want %q", tier, MembershipPremium)
	}

	menuUpsellOnly := map[string]any{
		"compactLinkRenderer": map[string]any{
			"title": map[string]any{"simpleText": "Get YouTube Premium"},
		},
	}
	if tier := detectMembershipTier(menuUpsellOnly); tier != MembershipFree {
		t.Fatalf("upsell-only tier = %q, want %q", tier, MembershipFree)
	}
}

func TestCaptionsAndSubtitleURLBuilder(t *testing.T) {
	doc := map[string]any{
		"captions": map[string]any{
			"playerCaptionsTracklistRenderer": map[string]any{
				"captionTracks": []any{
					map[string]any{
						"vssId":          ".en",
						"languageCode":   "en",
						"name":           map[string]any{"simpleText": "English"},
						"baseUrl":        testSchemeHost + "/api/timedtext?v=abc12345678&lang=en&expire=99999",
						"isTranslatable": true,
					},
					map[string]any{
						"vssId":          "a.ja",
						"languageCode":   "ja",
						"kind":           "asr",
						"name":           map[string]any{"simpleText": "Japanese (auto-generated)"},
						"baseUrl":        testSchemeHost + "/api/timedtext?v=abc12345678&lang=ja&kind=asr",
						"isTranslatable": true,
					},
				},
			},
		},
	}
	tracks := parseCaptions(doc)
	if len(tracks) != 2 {
		t.Fatalf("len(tracks) = %d, want 2", len(tracks))
	}
	if tracks[0].ID != ".en" || tracks[0].Auto || !tracks[0].IsTranslatable {
		t.Fatalf("track[0] = %+v", tracks[0])
	}
	if tracks[1].ID != "a.ja" || !tracks[1].Auto || !tracks[1].IsTranslatable {
		t.Fatalf("track[1] = %+v", tracks[1])
	}

	json3URL := BuildSubtitleURL(tracks[0].BaseURL, "json3", SubtitleTargetLang(LocaleZhHK))
	u, err := url.Parse(json3URL)
	if err != nil {
		t.Fatalf("parse built URL: %v", err)
	}
	if u.Query().Get("fmt") != "json3" || u.Query().Get("tlang") != "zh-Hant" || u.Query().Get("expire") != "99999" {
		t.Fatalf("unexpected query params: %s", u.RawQuery)
	}
	vttURL := BuildSubtitleURL(tracks[0].BaseURL, "vtt", "")
	if !strings.Contains(vttURL, "fmt=vtt") || strings.Contains(vttURL, "tlang=") {
		t.Fatalf("unexpected vtt URL: %s", vttURL)
	}
}

func TestPlaybackTrackingAndReportWatchtime(t *testing.T) {
	var gotQuery url.Values
	var gotAccept string
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		gotQuery = r.URL.Query()
		gotAccept = r.Header.Get("Accept-Language")
		w.WriteHeader(http.StatusNoContent)
	}))
	defer srv.Close()

	doc := map[string]any{
		"playbackTracking": map[string]any{
			"videostatsPlaybackUrl":  map[string]any{"baseUrl": srv.URL + "/api/stats/playback?docid=dQw4w9WgXcQ"},
			"videostatsWatchtimeUrl": map[string]any{"baseUrl": srv.URL + "/api/stats/watchtime?docid=dQw4w9WgXcQ"},
		},
	}
	tr := parsePlaybackTracking(doc)
	if tr.PlaybackURL == "" || tr.WatchtimeURL == "" {
		t.Fatalf("parsePlaybackTracking = %+v", tr)
	}

	c := New(Config{BaseURL: srv.URL, HTTPClient: srv.Client(), Locale: LocaleZhTW})
	if err := c.ReportWatchtime(context.Background(), tr, "dQw4w9WgXcQ", 42.5, 212.0, true); err != nil {
		t.Fatalf("ReportWatchtime: %v", err)
	}
	if gotQuery.Get("docid") != "dQw4w9WgXcQ" || gotQuery.Get("cmt") != "42.500" || gotQuery.Get("state") != "playing" || gotQuery.Get("hl") != "zh-TW" {
		t.Fatalf("watchtime query = %v", gotQuery)
	}
	if gotAccept != "zh-TW,zh-HK;q=0.9,en;q=0.8" {
		t.Fatalf("watchtime Accept-Language = %q", gotAccept)
	}
}

func TestNormalizeLibraryBrowseIDAndPlaylistRenderer(t *testing.T) {
	if got := NormalizeLibraryBrowseID("WL"); got != BrowseWatchLater {
		t.Fatalf("WL -> %q, want %q", got, BrowseWatchLater)
	}
	if got := NormalizeLibraryBrowseID("LL"); got != BrowseLiked {
		t.Fatalf("LL -> %q, want %q", got, BrowseLiked)
	}
	if got := NormalizeLibraryBrowseID("history"); got != BrowseHistory {
		t.Fatalf("history -> %q, want %q", got, BrowseHistory)
	}
	if got := NormalizeLibraryBrowseID("FEplaylist_aggregation"); got != BrowsePlaylists {
		t.Fatalf("FEplaylist_aggregation -> %q, want %q", got, BrowsePlaylists)
	}
	if got := NormalizeLibraryBrowseID("subscriptions"); got != BrowseSubs {
		t.Fatalf("subscriptions -> %q, want %q", got, BrowseSubs)
	}

	doc := map[string]any{
		"gridPlaylistRenderer": map[string]any{
			"playlistId":          "PLtest12345",
			"title":               map[string]any{"simpleText": "My 4K Collection"},
			"videoCountShortText": map[string]any{"simpleText": "18"},
			"navigationEndpoint": map[string]any{
				"watchEndpoint": map[string]any{"videoId": "dQw4w9WgXcQ"},
			},
			"thumbnail": map[string]any{
				"thumbnails": []any{map[string]any{"url": testSchemeHost + "/thumb.jpg"}},
			},
		},
	}
	items, _ := collectVideosAndContinuation(doc)
	if len(items) != 1 {
		t.Fatalf("len(items) = %d, want 1", len(items))
	}
	if items[0].PlaylistID != "PLtest12345" || items[0].Title != "My 4K Collection" || items[0].ID != "dQw4w9WgXcQ" {
		t.Fatalf("parsed gridPlaylistRenderer = %+v", items[0])
	}
}
