package core

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"net/http/httptest"
	"sync"
	"testing"
	"time"

	"douyin/internal/dy"
	"douyin/internal/hg"
	"douyin/internal/yt"
)

const testOrigin = "http" + "://localhost"

type fakeYTService struct {
	mu             sync.Mutex
	locale         yt.LocaleProfile
	signedIn       bool
	account        yt.Account
	homeCalls      int
	homeCursors    []string
	homePages      map[string]yt.FeedPage
	libraryPages   map[string]yt.FeedPage
	subsPages      map[string]yt.FeedPage
	watchSession   *yt.WatchSession
	playlistDetail yt.VideoDetail
	watchtimeCalls []watchtimeCall
}

type watchtimeCall struct {
	videoID string
	posSec  float64
	durSec  float64
	playing bool
	tr      yt.PlaybackTracking
}

func newFakeYTService(cfg yt.Config) *fakeYTService {
	return &fakeYTService{
		locale:       yt.ResolveLocale(cfg.Locale),
		signedIn:     true,
		homePages:    map[string]yt.FeedPage{},
		libraryPages: map[string]yt.FeedPage{},
		subsPages:    map[string]yt.FeedPage{},
		account: yt.Account{
			Name:           "Hobert",
			Handle:         "@hobert03",
			Avatar:         testOrigin + "/avatar-s88",
			MembershipTier: yt.MembershipPremiumLite,
		},
	}
}

func (f *fakeYTService) Home(_ context.Context, cont string) (yt.FeedPage, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.homeCalls++
	f.homeCursors = append(f.homeCursors, cont)
	if p, ok := f.homePages[cont]; ok {
		return p, nil
	}
	return yt.FeedPage{}, nil
}

func (f *fakeYTService) TopicFeed(context.Context, string, string) (yt.FeedPage, error) {
	return yt.FeedPage{}, nil
}

func (f *fakeYTService) Subscriptions(_ context.Context, cont string) (yt.FeedPage, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	return f.subsPages[cont], nil
}

func (f *fakeYTService) LibraryFeed(_ context.Context, browseID, cont string) (yt.FeedPage, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	return f.libraryPages[browseID+"|"+cont], nil
}

func (f *fakeYTService) FillOwners(context.Context, []yt.Video)                          {}
func (f *fakeYTService) Search(context.Context, string, string) (yt.FeedPage, error)     { return yt.FeedPage{}, nil }
func (f *fakeYTService) Suggest(context.Context, string) ([]string, error)               { return nil, nil }
func (f *fakeYTService) SetSigning(string, int)                                          {}
func (f *fakeYTService) FastWatchReady() bool                                            { return true }
func (f *fakeYTService) HomeSigning(context.Context) (yt.PageSigning, error)             { return yt.PageSigning{}, nil }
func (f *fakeYTService) Comments(context.Context, string) (yt.CommentPage, error)        { return yt.CommentPage{}, nil }
func (f *fakeYTService) Channel(context.Context, string, string) (yt.ChannelInfo, error) { return yt.ChannelInfo{}, nil }
func (f *fakeYTService) FetchSubtitles(context.Context, yt.SubtitleTrack) ([]yt.SubtitleCue, error) {
	return nil, nil
}
func (f *fakeYTService) TranslateSubtitles(context.Context, []yt.SubtitleCue, string) ([]yt.SubtitleCue, error) {
	return nil, nil
}
func (f *fakeYTService) SetLiked(context.Context, string, bool) error      { return nil }
func (f *fakeYTService) SetSubscribed(context.Context, string, bool) error { return nil }
func (f *fakeYTService) AddToWatchLater(context.Context, string) error     { return nil }

func (f *fakeYTService) Watch(_ context.Context, _ string) (*yt.WatchSession, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	return f.watchSession, nil
}

func (f *fakeYTService) WatchDetail(_ context.Context, id, _ string, _ bool) (yt.VideoDetail, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	if f.watchSession != nil {
		return f.watchSession.Detail, nil
	}
	return yt.VideoDetail{Video: yt.Video{ID: id}}, nil
}

func (f *fakeYTService) WatchDetailInPlaylist(_ context.Context, _, _, _ string) (yt.VideoDetail, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	return f.playlistDetail, nil
}

func (f *fakeYTService) ReportWatchtime(_ context.Context, tr yt.PlaybackTracking, videoID string, posSec, durSec float64, playing bool) error {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.watchtimeCalls = append(f.watchtimeCalls, watchtimeCall{
		videoID: videoID, posSec: posSec, durSec: durSec, playing: playing, tr: tr,
	})
	return nil
}

func (f *fakeYTService) StartDeviceLogin(context.Context) (yt.DeviceAuthCode, error) {
	return yt.DeviceAuthCode{}, nil
}
func (f *fakeYTService) PollDeviceLogin(context.Context, string) (yt.DeviceAuthPollResult, error) {
	return yt.DeviceAuthPollResult{}, nil
}
func (f *fakeYTService) Logout() error { f.signedIn = false; return nil }
func (f *fakeYTService) CurrentAccount() yt.Account {
	f.mu.Lock()
	defer f.mu.Unlock()
	return f.account
}
func (f *fakeYTService) Account(context.Context) (yt.Account, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	return f.account, nil
}
func (f *fakeYTService) HasSession() bool { return f.signedIn }
func (f *fakeYTService) Locale() yt.LocaleProfile {
	f.mu.Lock()
	defer f.mu.Unlock()
	return f.locale
}
func (f *fakeYTService) SetLocale(code string) (yt.LocaleProfile, error) {
	p, ok := yt.ParseLocale(code)
	if !ok {
		return yt.LocaleProfile{}, fmt.Errorf("unsupported locale: %s", code)
	}
	f.mu.Lock()
	f.locale = p
	f.mu.Unlock()
	return p, nil
}
func (f *fakeYTService) SetProxy(string) error                            { return nil }
func (f *fakeYTService) Image(context.Context, string) ([]byte, error)    { return nil, nil }
func (f *fakeYTService) FetchText(context.Context, string) (string, error) { return "", nil }
func (f *fakeYTService) WaaCreate(context.Context) (*yt.BotGuardChallenge, error) {
	return nil, nil
}
func (f *fakeYTService) WaaGenerateIT(context.Context, string, string) (string, int, error) {
	return "", 0, nil
}
func (f *fakeYTService) MediaClient() *http.Client      { return http.DefaultClient }
func (f *fakeYTService) MediaHeaders() map[string]string { return map[string]string{} }

func newTestCoreForV12(t *testing.T, fakeYT *fakeYTService) *Core {
	t.Helper()
	origYT := newYTService
	newYTService = func(cfg yt.Config) yt.Service {
		if fakeYT == nil {
			return newFakeYTService(cfg)
		}
		if cfg.Locale != "" {
			_, _ = fakeYT.SetLocale(cfg.Locale)
		}
		return fakeYT
	}
	t.Cleanup(func() { newYTService = origYT })

	dataDir := t.TempDir()
	settings := openSettings(dataDir + "/tv-settings.json")
	c := &Core{
		modes:      map[Mode]*lazyMode{},
		modeList:   append([]Mode(nil), builtinModes...),
		hidden:     openHidden(dataDir + "/hub-hidden.json"),
		preResolve: newPreResolveCache(4, 2*time.Minute),
	}
	c.env = &env{
		dataDir:    dataDir,
		cacheDir:   t.TempDir(),
		profileDir: dataDir,
		token:      "test-token",
		settings:   settings,
		events:     &events{},
		bridge:     &bridge{},
	}
	for _, m := range builtinModes {
		c.modes[m] = &lazyMode{mode: m}
	}
	registerEnvCore(c.env, c)
	t.Cleanup(func() { unregisterEnvCore(c.env) })
	return c
}

func doAPI(t *testing.T, h http.Handler, method, path string, body any) *httptest.ResponseRecorder {
	t.Helper()
	var buf bytes.Buffer
	if body != nil {
		if err := json.NewEncoder(&buf).Encode(body); err != nil {
			t.Fatalf("encode body: %v", err)
		}
	}
	req := httptest.NewRequest(method, path, &buf)
	req.Header.Set("Authorization", "Bearer test-token")
	req.Header.Set("Content-Type", "application/json")
	rr := httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	return rr
}

func TestLocaleHotReloadAndHomeCacheInvalidation(t *testing.T) {
	fyt := newFakeYTService(yt.Config{})
	fyt.homePages[""] = yt.FeedPage{
		Items:        []yt.Video{{ID: "vid00000001", Title: "HK Home", ChannelID: "ch1"}},
		Continuation: "cont-1",
	}
	c := newTestCoreForV12(t, fyt)
	h := c.routes()

	rr := doAPI(t, h, http.MethodGet, "/api/locale", nil)
	if rr.Code != http.StatusOK {
		t.Fatalf("GET /api/locale = %d: %s", rr.Code, rr.Body.String())
	}
	var locResp map[string]any
	_ = json.Unmarshal(rr.Body.Bytes(), &locResp)
	if locResp["locale"] != "zh-HK" || locResp["hl"] != "zh-HK" || locResp["gl"] != "HK" {
		t.Fatalf("unexpected default locale response: %v", locResp)
	}

	rr1 := doAPI(t, h, http.MethodGet, "/api/v1/modes/youtube/feed?channel=home", nil)
	rr2 := doAPI(t, h, http.MethodGet, "/api/v1/modes/youtube/feed?channel=home", nil)
	if rr1.Code != http.StatusOK || rr2.Code != http.StatusOK {
		t.Fatalf("home feed status = %d, %d", rr1.Code, rr2.Code)
	}
	if fyt.homeCalls != 1 {
		t.Fatalf("homeCalls before locale switch = %d, want 1 (cached)", fyt.homeCalls)
	}

	rr = doAPI(t, h, http.MethodPost, "/api/locale", map[string]string{"locale": "zh-TW"})
	if rr.Code != http.StatusOK {
		t.Fatalf("POST /api/locale = %d: %s", rr.Code, rr.Body.String())
	}
	if fyt.Locale().Code != yt.LocaleZhTW {
		t.Fatalf("fyt.Locale() = %q, want zh-TW", fyt.Locale().Code)
	}

	rr3 := doAPI(t, h, http.MethodGet, "/api/v1/modes/youtube/feed?channel=home", nil)
	if rr3.Code != http.StatusOK {
		t.Fatalf("home feed after locale switch = %d", rr3.Code)
	}
	if fyt.homeCalls != 2 {
		t.Fatalf("homeCalls after locale switch = %d, want 2 (cache cleared)", fyt.homeCalls)
	}
}

func TestYouTubeAuthStatusAdditiveFields(t *testing.T) {
	fyt := newFakeYTService(yt.Config{})
	c := newTestCoreForV12(t, fyt)
	if _, err := c.mode(ModeYouTube); err != nil {
		t.Fatalf("load youtube mode: %v", err)
	}
	rr := doAPI(t, c.routes(), http.MethodGet, "/api/v1/auth/status", nil)
	if rr.Code != http.StatusOK {
		t.Fatalf("GET /api/v1/auth/status = %d: %s", rr.Code, rr.Body.String())
	}
	var resp struct {
		Modes map[Mode]AuthState `json:"modes"`
	}
	if err := json.Unmarshal(rr.Body.Bytes(), &resp); err != nil {
		t.Fatalf("decode auth status: %v", err)
	}
	ytAuth := resp.Modes[ModeYouTube]
	if !ytAuth.SignedIn || ytAuth.Account != "Hobert" || ytAuth.AccountName != "Hobert" ||
		ytAuth.Handle != "@hobert03" || ytAuth.AvatarURL != testOrigin+"/avatar-s88" ||
		ytAuth.MembershipTier != yt.MembershipPremiumLite {
		t.Fatalf("unexpected YouTube AuthState: %+v", ytAuth)
	}
}

func TestYouTubeLibraryPaginationAndWatchtimeSync(t *testing.T) {
	fyt := newFakeYTService(yt.Config{})
	fyt.libraryPages[yt.BrowseHistory+"|"] = yt.FeedPage{
		Items:        []yt.Video{{ID: "hist0000001", Title: "History 1"}},
		Continuation: "hist-p2",
	}
	fyt.libraryPages[yt.BrowseWatchLater+"|"] = yt.FeedPage{
		Items: []yt.Video{{ID: "wl000000001", Title: "Watch Later 1"}},
	}
	fyt.libraryPages[yt.BrowseLiked+"|"] = yt.FeedPage{
		Items: []yt.Video{{ID: "ll000000001", Title: "Liked 1"}},
	}
	fyt.libraryPages[yt.BrowsePlaylists+"|"] = yt.FeedPage{
		Items: []yt.Video{{ID: "pl000000001", PlaylistID: "PL999", Title: "Playlist 1"}},
	}
	fyt.subsPages[""] = yt.FeedPage{
		Items: []yt.Video{{ID: "sub00000001", Title: "Sub 1"}},
	}

	c := newTestCoreForV12(t, fyt)
	h := c.routes()

	for _, tc := range []struct {
		section string
		wantID  string
		wantCur string
	}{
		{"FEhistory", "hist0000001", "hist-p2"},
		{"WL", "wl000000001", ""},
		{"LL", "ll000000001", ""},
		{"FEplaylist_aggregation", "pl000000001", ""},
		{"FEsubscriptions", "sub00000001", ""},
	} {
		rr := doAPI(t, h, http.MethodGet, "/api/youtube/library?section="+tc.section, nil)
		if rr.Code != http.StatusOK {
			t.Fatalf("library(%s) status=%d: %s", tc.section, rr.Code, rr.Body.String())
		}
		var page FeedPage
		_ = json.Unmarshal(rr.Body.Bytes(), &page)
		if len(page.Items) != 1 || page.Items[0].ID != tc.wantID || page.NextCursor != tc.wantCur {
			t.Fatalf("library(%s) = %+v", tc.section, page)
		}
	}

	ym, err := c.youtube()
	if err != nil {
		t.Fatalf("youtube(): %v", err)
	}
	ym.noteTracking("dQw4w9WgXcQ", yt.PlaybackTracking{
		WatchtimeURL: testOrigin + "/api/stats/watchtime?docid=dQw4w9WgXcQ",
	})
	rr := doAPI(t, h, http.MethodPost, "/api/youtube/watchtime", map[string]any{
		"videoId":     "dQw4w9WgXcQ",
		"positionSec": 88.5,
		"durationSec": 212,
		"playing":     true,
	})
	if rr.Code != http.StatusOK {
		t.Fatalf("POST /api/youtube/watchtime = %d: %s", rr.Code, rr.Body.String())
	}
	if len(fyt.watchtimeCalls) != 1 || fyt.watchtimeCalls[0].videoID != "dQw4w9WgXcQ" || fyt.watchtimeCalls[0].posSec != 88.5 {
		t.Fatalf("watchtimeCalls = %+v", fyt.watchtimeCalls)
	}
}

func TestYouTubeHomeStrictDedupContinuationAndChannelSpacing(t *testing.T) {
	seen := newSeenVideoSet(1000)
	batch := make([]yt.Video, 1005)
	for i := range batch {
		batch[i] = yt.Video{ID: fmt.Sprintf("vid%08d", i)}
	}
	got := seen.FilterNew(batch)
	if len(got) != 1005 || seen.Len() != 1000 {
		t.Fatalf("seen len=%d want 1000, filtered=%d", seen.Len(), len(got))
	}
	if seen.Has("vid00000000") || !seen.Has("vid00001004") {
		t.Fatalf("FIFO eviction failed: has(0)=%v has(1004)=%v", seen.Has("vid00000000"), seen.Has("vid00001004"))
	}

	clustered := []yt.Video{
		{ID: "a1", ChannelID: "chA"},
		{ID: "a2", ChannelID: "chA"},
		{ID: "s1", ChannelID: "chS1", IsShort: true},
		{ID: "s2", ChannelID: "chS2", IsShort: true},
		{ID: "b1", ChannelID: "chB"},
		{ID: "c1", ChannelID: "chC"},
		{ID: "d1", ChannelID: "chD"},
		{ID: "e1", ChannelID: "chE"},
		{ID: "f1", ChannelID: "chF"},
	}
	spaced := spreadByChannelAndShorts(clustered, ytChannelSpreadWin)
	if len(spaced) != len(clustered) {
		t.Fatalf("spread dropped items: got %d want %d", len(spaced), len(clustered))
	}
	for i := 1; i < len(spaced); i++ {
		if spaced[i].ChannelID == spaced[i-1].ChannelID {
			t.Fatalf("adjacent same channel at %d: %+v", i, spaced)
		}
		if spaced[i].IsShort && spaced[i-1].IsShort {
			t.Fatalf("adjacent Shorts at %d: %+v", i, spaced)
		}
	}

	fyt := newFakeYTService(yt.Config{})
	fyt.homePages[""] = yt.FeedPage{
		Items:        []yt.Video{{ID: "v1", ChannelID: "c1"}, {ID: "v2", ChannelID: "c2"}},
		Continuation: "cont-page-2",
	}
	fyt.homePages["cont-page-2"] = yt.FeedPage{
		Items:        []yt.Video{{ID: "v1", ChannelID: "c1"}, {ID: "v2", ChannelID: "c2"}, {ID: "v3", ChannelID: "c3"}},
		Continuation: "cont-page-3",
	}
	c := newTestCoreForV12(t, fyt)
	h := c.routes()

	rr1 := doAPI(t, h, http.MethodGet, "/api/v1/modes/youtube/feed?channel=home", nil)
	var p1 FeedPage
	_ = json.Unmarshal(rr1.Body.Bytes(), &p1)
	if len(p1.Items) != 2 || p1.NextCursor != "cont-page-2" {
		t.Fatalf("page1 = %+v", p1)
	}

	rr2 := doAPI(t, h, http.MethodGet, "/api/v1/modes/youtube/feed?channel=home&filter=refresh%3D1", nil)
	var p2 FeedPage
	_ = json.Unmarshal(rr2.Body.Bytes(), &p2)
	if len(p2.Items) != 1 || p2.Items[0].ID != "v3" || p2.NextCursor != "cont-page-3" {
		t.Fatalf("refresh page2 = %+v (cursors called: %v)", p2, fyt.homeCursors)
	}
	if len(fyt.homeCursors) != 2 || fyt.homeCursors[1] != "cont-page-2" {
		t.Fatalf("expected refresh to chain cont-page-2, got cursors=%v", fyt.homeCursors)
	}
}

func TestYouTubeDetailPlaylistAndAudioSubtitles(t *testing.T) {
	fyt := newFakeYTService(yt.Config{})
	fyt.playlistDetail = yt.VideoDetail{
		Video: yt.Video{ID: "dQw4w9WgXcQ", PlaylistID: "PLabc", Title: "Demo"},
		Playlist: yt.Playlist{
			Title: "Demo Playlist",
			Items: []yt.Video{{ID: "dQw4w9WgXcQ", Title: "Ep 1"}, {ID: "9bZkp7q19f0", Title: "Ep 2"}},
		},
		Related: []yt.Video{{ID: "rel00000001", Title: "Watch Next 1"}},
	}
	c := newTestCoreForV12(t, fyt)
	h := c.routes()

	rr := doAPI(t, h, http.MethodGet, `/api/v1/modes/youtube/detail?id=dQw4w9WgXcQ&extra=%7B%22playlistId%22%3A%22PLabc%22%7D`, nil)
	if rr.Code != http.StatusOK {
		t.Fatalf("detail status=%d: %s", rr.Code, rr.Body.String())
	}
	var det Detail
	_ = json.Unmarshal(rr.Body.Bytes(), &det)
	if det.Playlist == nil || det.Playlist.ID != "PLabc" || len(det.Playlist.Items) != 2 {
		t.Fatalf("detail.Playlist = %+v", det.Playlist)
	}
	if len(det.Related) != 1 || det.Related[0].ID != "rel00000001" {
		t.Fatalf("detail.Related = %+v", det.Related)
	}

	ym, err := c.youtube()
	if err != nil {
		t.Fatalf("youtube(): %v", err)
	}
	subTracks := ym.subtitleTracks([]yt.SubtitleTrack{
		{ID: ".en", Lang: "en", Name: "English", BaseURL: testOrigin + "/api/timedtext?v=abc&lang=en", Auto: false, IsTranslatable: true},
		{ID: "a.ja", Lang: "ja", Name: "Japanese", BaseURL: testOrigin + "/api/timedtext?v=abc&lang=ja", Auto: true, IsTranslatable: true},
	})
	if len(subTracks) != 2 {
		t.Fatalf("len(subTracks) = %d, want 2", len(subTracks))
	}
	if subTracks[0].ID != ".en" || subTracks[0].IsAutoGenerated || !subTracks[0].IsTranslatable || subTracks[0].TargetLang != "zh-Hant" {
		t.Fatalf("subTracks[0] = %+v", subTracks[0])
	}
	if !subTracks[1].IsAutoGenerated || subTracks[1].TranslatedJSON3URL == "" {
		t.Fatalf("subTracks[1] = %+v", subTracks[1])
	}

	fmts := []yt.Format{
		{Itag: 140, IsAudio: true, Codecs: "mp4a.40.2", MimeType: "audio/mp4", Bitrate: 128000, AudioTrackID: "en.4", AudioTrackName: "English (original)", AudioIsOriginal: true},
		{Itag: 140, IsAudio: true, Codecs: "mp4a.40.2", MimeType: "audio/mp4", Bitrate: 128000, AudioTrackID: "zh-HK.6", AudioTrackName: "Cantonese", AudioIsDefault: true},
	}
	_, picked := yt.PickFormatsWithAudio(fmts, 1080, "zh-HK.6", true, false)
	var sess PlaySession
	ym.populateAudioTracks(&sess, fmts, picked)
	if len(sess.AudioTracks) != 2 || sess.AudioTrack == nil || sess.AudioTrack.ID != "zh-HK.6" {
		t.Fatalf("AudioTracks=%+v AudioTrack=%+v", sess.AudioTracks, sess.AudioTrack)
	}
}

type fakeHGPreResolveSvc struct {
	hg.Service
	resolveCount int
}

func (f *fakeHGPreResolveSvc) ListEpisodes(context.Context, string) ([]hg.Episode, error) {
	return []hg.Episode{{ID: "ep-1", Index: 1}, {ID: "ep-2", Index: 2}}, nil
}

func (f *fakeHGPreResolveSvc) ResolvePlayback(_ context.Context, epID string) (hg.Playback, error) {
	f.resolveCount++
	return hg.Playback{
		EpisodeID: epID,
		Streams: []hg.Stream{
			{Definition: "1080P", URL: testOrigin + "/hg/" + epID + ".mp4", Width: 1080, Height: 1920},
		},
	}, nil
}

func (f *fakeHGPreResolveSvc) MediaClient() *http.Client { return http.DefaultClient }

func TestWarmupAndPreResolveCacheDouyinHongguo(t *testing.T) {
	now := time.Now()
	cache := newPreResolveCache(2, 30*time.Second)
	cache.now = func() time.Time { return now }
	cache.Put("k1", PreResolveEntry{ID: "1", PlayURL: testOrigin + "/1.mp4"})
	cache.Put("k2", PreResolveEntry{ID: "2", PlayURL: testOrigin + "/2.mp4"})
	cache.Put("k3", PreResolveEntry{ID: "3", PlayURL: testOrigin + "/3.mp4"})
	if cache.Len() != 2 {
		t.Fatalf("cache.Len() = %d, want 2", cache.Len())
	}
	if _, ok := cache.Get("k1"); ok {
		t.Fatalf("k1 should have been evicted by maxEntries=2")
	}
	now = now.Add(31 * time.Second)
	if _, ok := cache.Get("k3"); ok {
		t.Fatalf("k3 should have expired after TTL")
	}

	c := newTestCoreForV12(t, nil)
	h := c.routes()

	rrW := doAPI(t, h, http.MethodPost, "/api/warmup", map[string]any{"hosts": []string{}})
	if rrW.Code != http.StatusOK {
		t.Fatalf("POST /api/warmup = %d: %s", rrW.Code, rrW.Body.String())
	}

	dm := &dyMode{e: c.env, videos: newVideoCache(), users: newUserCache()}
	dm.videos.put("dy123", dy.Video{
		ID:      "dy123",
		PlayURL: testOrigin + "/dy123.mp4",
		Qualities: []dy.Quality{
			{Name: "1080P", URL: testOrigin + "/dy123-1080p.mp4"},
		},
	})
	c.modes[ModeDouyin] = &lazyMode{mode: ModeDouyin, a: dm}

	rrPreDY := doAPI(t, h, http.MethodPost, "/api/preresolve", PreResolveRequest{
		Source: ModeDouyin, ID: "dy123", Quality: "1080P",
	})
	if rrPreDY.Code != http.StatusOK {
		t.Fatalf("POST /api/preresolve (douyin) = %d: %s", rrPreDY.Code, rrPreDY.Body.String())
	}
	var dyEntry PreResolveEntry
	_ = json.Unmarshal(rrPreDY.Body.Bytes(), &dyEntry)
	if dyEntry.PlayURL != testOrigin+"/dy123-1080p.mp4" || dyEntry.StreamType != "progressive" {
		t.Fatalf("dy preResolve = %+v", dyEntry)
	}

	rrGetDY := doAPI(t, h, http.MethodGet, "/api/preresolve?source=douyin&id=dy123&quality=1080P", nil)
	var dyHit PreResolveEntry
	_ = json.Unmarshal(rrGetDY.Body.Bytes(), &dyHit)
	if !dyHit.Cached || dyHit.PlayURL != dyEntry.PlayURL {
		t.Fatalf("GET /api/preresolve (douyin) = %+v", dyHit)
	}

	fhg := &fakeHGPreResolveSvc{}
	hm := &hongguoMode{
		e: c.env, svc: fhg,
		series:   newAdaptCache[hg.Series](8),
		episodes: newAdaptCache[[]hg.Episode](8),
		seasons:  newAdaptCache[[]hg.Season](8),
	}
	c.modes[ModeHongguo] = &lazyMode{mode: ModeHongguo, a: hm}

	rrPreHG1 := doAPI(t, h, http.MethodPost, "/api/preresolve", PreResolveRequest{
		Source: ModeHongguo, ID: "series-1", EpisodeIndex: 1,
	})
	rrPreHG2 := doAPI(t, h, http.MethodPost, "/api/preresolve", PreResolveRequest{
		Source: ModeHongguo, ID: "series-1", EpisodeIndex: 1,
	})
	if rrPreHG1.Code != http.StatusOK || rrPreHG2.Code != http.StatusOK {
		t.Fatalf("hongguo preresolve status = %d, %d", rrPreHG1.Code, rrPreHG2.Code)
	}
	if fhg.resolveCount != 1 {
		t.Fatalf("hongguo ResolvePlayback called %d times, want 1 (cached)", fhg.resolveCount)
	}
}
