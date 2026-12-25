package core

import (
	"context"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/url"
	"runtime/debug"
	"strconv"
	"strings"
	"sync"
	"time"

	"douyin/internal/hub"
	"douyin/internal/media"
	"douyin/internal/netproxy"
	"douyin/internal/yt"
)

func init() { constructors[ModeYouTube] = newYTMode }

// newYTService builds the YouTube client; tests swap in a fake.
var newYTService = func(cfg yt.Config) yt.Service { return yt.New(cfg) }

const (
	ytTimeout           = 40 * time.Second
	ytSeenVideoCap      = 1000
	ytChannelSpreadWin  = 6
	ytHomeMaxChainPages = 3
	ytHomeMinItems      = 6
	ytHomeCacheTTL      = 5 * time.Minute
	ytWatchCacheTTL     = 8 * time.Minute
	ytWatchCacheMax     = 20
	ytTrackingCap       = 64
	ytAuthHydrateBudget = 4 * time.Second
)

// seenVideoSet is a thread-safe bounded FIFO set of seen YouTube video IDs
// used to strictly deduplicate home recommendations across pagination and
// continuation tokens.
type seenVideoSet struct {
	mu    sync.Mutex
	cap   int
	set   map[string]struct{}
	order []string
}

func newSeenVideoSet(capacity int) *seenVideoSet {
	if capacity <= 0 {
		capacity = ytSeenVideoCap
	}
	return &seenVideoSet{
		cap: capacity,
		set: make(map[string]struct{}, min(capacity, 256)),
	}
}

func (s *seenVideoSet) FilterNew(vs []yt.Video) []yt.Video {
	s.mu.Lock()
	defer s.mu.Unlock()
	out := make([]yt.Video, 0, len(vs))
	for _, v := range vs {
		id := strings.TrimSpace(v.ID)
		if id == "" {
			continue
		}
		if _, dup := s.set[id]; dup {
			continue
		}
		s.addLocked(id)
		out = append(out, v)
	}
	return out
}

func (s *seenVideoSet) addLocked(id string) {
	if _, exists := s.set[id]; exists {
		return
	}
	if len(s.order) >= s.cap {
		evict := s.order[0]
		s.order = s.order[1:]
		delete(s.set, evict)
	}
	s.set[id] = struct{}{}
	s.order = append(s.order, id)
}

func (s *seenVideoSet) Has(id string) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	_, ok := s.set[id]
	return ok
}

func (s *seenVideoSet) Len() int {
	s.mu.Lock()
	defer s.mu.Unlock()
	return len(s.set)
}

func (s *seenVideoSet) Clear() {
	s.mu.Lock()
	clear(s.set)
	s.order = nil
	s.mu.Unlock()
}

// spreadByChannelAndShorts reorders videos with a lightweight greedy window
// constraint (default window = 6) so consecutive items avoid repeating the
// same channel or clustering Shorts back-to-back, while preserving all items.
func spreadByChannelAndShorts(vs []yt.Video, window int) []yt.Video {
	if len(vs) <= 2 || window <= 1 {
		return vs
	}
	rem := make([]yt.Video, len(vs))
	copy(rem, vs)
	out := make([]yt.Video, 0, len(vs))

	channelKey := func(v yt.Video) string {
		if id := strings.TrimSpace(v.ChannelID); id != "" {
			return "id:" + id
		}
		if a := strings.ToLower(strings.TrimSpace(v.Author)); a != "" {
			return "name:" + a
		}
		return ""
	}
	recentHasChannel := func(key string) bool {
		if key == "" {
			return false
		}
		start := max(0, len(out)-(window-1))
		for i := start; i < len(out); i++ {
			if channelKey(out[i]) == key {
				return true
			}
		}
		return false
	}
	recentHasShort := func() bool {
		start := max(0, len(out)-(window-1))
		for i := start; i < len(out); i++ {
			if out[i].IsShort {
				return true
			}
		}
		return false
	}

	for len(rem) > 0 {
		pick := -1
		// Pass 1: satisfy both channel spacing and Shorts spacing.
		for i, v := range rem {
			if recentHasChannel(channelKey(v)) {
				continue
			}
			if v.IsShort && recentHasShort() {
				continue
			}
			pick = i
			break
		}
		// Pass 2: relax Shorts window to avoid consecutive Shorts while keeping channel spacing.
		if pick < 0 {
			lastShort := len(out) > 0 && out[len(out)-1].IsShort
			for i, v := range rem {
				if recentHasChannel(channelKey(v)) {
					continue
				}
				if v.IsShort && lastShort {
					continue
				}
				pick = i
				break
			}
		}
		// Pass 3: relax Shorts completely, keep channel spacing.
		if pick < 0 {
			for i, v := range rem {
				if !recentHasChannel(channelKey(v)) {
					pick = i
					break
				}
			}
		}
		// Pass 4: all remaining items share recent channels; pick the one furthest back.
		if pick < 0 {
			bestIdx := 0
			bestDist := -1
			for i, v := range rem {
				k := channelKey(v)
				dist := len(out) + 1
				for j := len(out) - 1; j >= 0; j-- {
					if channelKey(out[j]) == k {
						dist = len(out) - j
						break
					}
				}
				if dist > bestDist {
					bestDist = dist
					bestIdx = i
				}
			}
			pick = bestIdx
		}
		out = append(out, rem[pick])
		rem = append(rem[:pick], rem[pick+1:]...)
	}
	return out
}

type cachedWatch struct {
	ws       *yt.WatchSession
	cachedAt time.Time
}

// ytMode is MyYouTube: yt's InnerTube client, signing through ytSigner.
type ytMode struct {
	base
	e    *env
	svc  yt.Service
	sign *ytSigner

	allowAV1, preferH264 bool

	seen *seenVideoSet

	mu           sync.Mutex
	devCodes     map[string]string              // QR session → device code
	comments     map[string]string              // video → its comments' first token
	tracking     map[string]yt.PlaybackTracking // video → /player playbackTracking URLs
	watchCache   map[string]cachedWatch         // video → short-lived streamingData cache
	homeCache    []MediaCard                    // cached initial home page
	homeNext     string                         // cached initial home continuation
	homeCachedAt time.Time
	homeLocale   string
	lastHomeCont string // last continuation token for "换一批 / 加载更多"
}

func newYTMode(e *env) (adapter, error) {
	av1 := media.SupportsAV1Hardware()
	s := e.settings.Get()
	cfg := yt.Config{
		ProfileDir: e.profileDir, // where a companion's youtube-session.json lands
		ProxyURL:   strings.TrimSpace(s.ProxyURL),
		Locale:     s.Locale,
		AllowAV1:   av1,
		PreferH264: !av1,
	}
	svc := newYTService(cfg)
	return &ytMode{
		e: e, svc: svc, sign: newYTSigner(e, svc),
		allowAV1: av1, preferH264: !av1,
		seen:       newSeenVideoSet(ytSeenVideoCap),
		devCodes:   map[string]string{},
		comments:   map[string]string{},
		tracking:   map[string]yt.PlaybackTracking{},
		watchCache: map[string]cachedWatch{},
	}, nil
}

// SetLocale hot-reloads YouTube's InnerTube locale and clears the home
// recommendation memory cache and session dedup state.
func (m *ytMode) SetLocale(code string) (yt.LocaleProfile, error) {
	prof, err := m.svc.SetLocale(code)
	if err != nil {
		return prof, err
	}
	m.ClearHomeCache()
	return prof, nil
}

// ClearHomeCache drops the in-memory home recommendation cache, continuation
// cursor, watch streamingData cache, and seenVideoIds session dedup set.
func (m *ytMode) ClearHomeCache() {
	if m.seen != nil {
		m.seen.Clear()
	}
	m.mu.Lock()
	m.homeCache = nil
	m.homeNext = ""
	m.homeCachedAt = time.Time{}
	m.homeLocale = ""
	m.lastHomeCont = ""
	clear(m.watchCache)
	m.mu.Unlock()
	debug.FreeOSMemory()
}

func (m *ytMode) getCachedWatch(id string) (*yt.WatchSession, bool) {
	if id == "" {
		return nil, false
	}
	m.mu.Lock()
	defer m.mu.Unlock()
	cw, ok := m.watchCache[id]
	if !ok {
		return nil, false
	}
	if time.Since(cw.cachedAt) > ytWatchCacheTTL || cw.ws == nil {
		delete(m.watchCache, id)
		return nil, false
	}
	return cw.ws, true
}

func (m *ytMode) putCachedWatch(id string, ws *yt.WatchSession) {
	if id == "" || ws == nil {
		return
	}
	m.mu.Lock()
	defer m.mu.Unlock()
	if m.watchCache == nil {
		m.watchCache = map[string]cachedWatch{}
	}
	if len(m.watchCache) >= ytWatchCacheMax {
		var oldestKey string
		var oldestAt time.Time
		for k, v := range m.watchCache {
			if oldestKey == "" || v.cachedAt.Before(oldestAt) {
				oldestKey = k
				oldestAt = v.cachedAt
			}
		}
		if oldestKey != "" {
			delete(m.watchCache, oldestKey)
		}
	}
	m.watchCache[id] = cachedWatch{ws: ws, cachedAt: time.Now()}
}

func isBotVerificationReason(raw string) bool {
	reason := strings.ToLower(strings.TrimSpace(raw))
	if reason == "" {
		return false
	}
	for _, kw := range []string{
		"bot", "captcha", "verify", "verification", "unusual traffic",
		"机器人", "機器人", "验证", "驗證", "人机", "人機", "異常流量", "异常流量",
	} {
		if strings.Contains(reason, kw) {
			return true
		}
	}
	return false
}

func (m *ytMode) Info(context.Context) ModeInfo {
	return ModeInfo{Ready: true, SignedIn: m.svc.HasSession(), NeedsProxy: noOverseasProxy(m.e)}
}

// noOverseasProxy tells whether neither the settings nor the system give a
// proxy, which YouTube and TikTok need from China.
func noOverseasProxy(e *env) bool {
	return strings.TrimSpace(e.settings.Get().ProxyURL) == "" && netproxy.System("https") == nil
}

// overseasErr is err as the TV should hear it: a site out of reach with no
// proxy set asks for one.
func overseasErr(e *env, site string, err error) error {
	if err == nil {
		return nil
	}
	var ce *Error
	if errors.As(err, &ce) {
		return err
	}
	if isNetFailure(err) && noOverseasProxy(e) {
		return ErrNeedProxy(site + " 连不上：请在设置里填写海外代理，或在电视系统里打开代理")
	}
	return err
}

// isNetFailure tells a connection that failed (refused, reset, DNS, timed
// out) from a site that answered.
func isNetFailure(err error) bool {
	if errors.Is(err, context.Canceled) {
		return false
	}
	var op *net.OpError
	var dns *net.DNSError
	var ne net.Error
	return errors.As(err, &op) || errors.As(err, &dns) || errors.Is(err, io.ErrUnexpectedEOF) ||
		(errors.As(err, &ne) && ne.Timeout())
}

func (m *ytMode) err(err error) error {
	if errors.Is(err, yt.ErrNeedLogin) {
		return ErrNeedLogin("请先登录 YouTube 账号")
	}
	return overseasErr(m.e, "YouTube", err)
}

var ytChannels = []ChannelTab{
	{ID: "home", Title: "首页", Kind: "grid"},
	{ID: "subs", Title: "订阅", Kind: "grid"},
	{ID: "music", Title: "音乐", Kind: "grid"},
	{ID: "news", Title: "新闻", Kind: "grid"},
	{ID: "courses", Title: "课程", Kind: "grid"},
	{ID: "sports", Title: "体育", Kind: "grid"},
	{ID: "live", Title: "直播", Kind: "live"},
}

// ytTopics maps a topic channel to its YouTube channel (yt.ExploreChannels).
var ytTopics = map[string]string{
	"music": yt.ExploreChannels[0].ID, "news": yt.ExploreChannels[1].ID,
	"courses": yt.ExploreChannels[2].ID, "sports": yt.ExploreChannels[3].ID,
	"live": yt.LiveChannelID,
}

// ytLibrary is 媒体库's shelves, each a library feed.
var ytLibrary = []struct{ id, title string }{
	{yt.BrowseHistory, "观看记录"},
	{yt.BrowseWatchLater, "稍后观看"},
	{yt.BrowseLiked, "喜欢的视频"},
	{yt.BrowsePlaylists, "播放清单"},
	{yt.BrowseSubs, "订阅频道"},
}

func isKnownYTLibraryBrowseID(bid string) bool {
	switch bid {
	case yt.BrowseHistory, yt.BrowseWatchLater, yt.BrowseLiked, yt.BrowsePlaylists, yt.BrowseSubs:
		return true
	default:
		return false
	}
}

func (m *ytMode) Channels(context.Context) ([]ChannelTab, error) { return ytChannels, nil }

func (m *ytMode) Feed(ctx context.Context, q FeedQuery) (FeedPage, error) {
	ctx, cancel := context.WithTimeout(ctx, ytTimeout)
	defer cancel()
	if cid, ok := strings.CutPrefix(q.Channel, "author:"); ok {
		return m.authorFeed(ctx, strings.TrimSpace(cid), q.Cursor)
	}
	var fetch func(context.Context, string) (yt.FeedPage, error)
	switch ch := q.Channel; ch {
	case "", "home":
		return m.homeFeed(ctx, q)
	case "subs":
		if !m.svc.HasSession() {
			return FeedPage{}, ErrNeedLogin("登录 YouTube 后查看订阅")
		}
		fetch = m.svc.Subscriptions
	case "library":
		if sec := strings.TrimSpace(q.Filter.Get("section")); sec != "" {
			return m.LibrarySection(ctx, sec, q.Cursor)
		}
		return m.library(ctx, q.Cursor)
	default:
		id, ok := ytTopics[ch]
		if !ok {
			return FeedPage{}, errNotFound("YouTube 没有这个频道：" + ch)
		}
		fetch = func(ctx context.Context, cont string) (yt.FeedPage, error) { return m.svc.TopicFeed(ctx, id, cont) }
	}
	p, err := fetch(ctx, q.Cursor)
	if err != nil {
		return FeedPage{}, m.err(err)
	}
	return FeedPage{Items: m.cards(p.Items), NextCursor: p.Continuation, HasMore: p.Continuation != ""}, nil
}

// authorFeed is a creator's page: a hero card (name, avatar, banner, subscribers)
// and the Videos tab, via InnerTube browse on the channel's browseId.
func (m *ytMode) authorFeed(ctx context.Context, channelID, cursor string) (FeedPage, error) {
	if channelID == "" {
		return FeedPage{}, errBadRequest("缺少频道 ID")
	}
	info, err := m.svc.Channel(ctx, channelID, cursor)
	if err != nil {
		return FeedPage{}, m.err(err)
	}
	p := FeedPage{Items: m.cards(info.Videos), NextCursor: info.Continuation, HasMore: info.Continuation != ""}
	if p.Items == nil {
		p.Items = []MediaCard{}
	}
	if cursor == "" {
		hero := MediaCard{
			Source: ModeYouTube, ID: "user:" + channelID, Title: info.Name, Subtitle: info.SubCountText,
			Author: info.Name, AuthorID: channelID, Cover: m.ytImageURL(info.Avatar),
			CoverFormat: "auto", Aspect: Aspect3x4,
			Extra: map[string]any{
				"kind": "user", "handle": info.Handle, "signature": info.Description,
				"followersText": info.SubCountText, "banner": m.ytImageURL(info.Banner),
				"followed": info.Subscribed,
			},
		}
		p.Hero = &hero
	}
	return p, nil
}

// homeFeed fetches YouTube home recommendations with:
// 1) In-memory cache for initial page (invalidated on locale hot-reload).
// 2) Proper InnerTube continuation chaining for "换一批 / 加载更多" (refresh=1 or cursor!= "").
// 3) Session-level bounded seenVideoIds dedup (cap 1000) across pages.
// 4) Lightweight channel/Shorts spacing (window 6).
func (m *ytMode) homeFeed(ctx context.Context, q FeedQuery) (FeedPage, error) {
	curLocale := m.svc.Locale().Code
	cursor := strings.TrimSpace(q.Cursor)
	refresh := q.Filter.Get("refresh") == "1" || strings.EqualFold(q.Filter.Get("refresh"), "true") ||
		q.Filter.Get("more") == "1" || strings.EqualFold(q.Filter.Get("more"), "true")
	reset := q.Filter.Get("reset") == "1" || strings.EqualFold(q.Filter.Get("reset"), "true")

	if reset {
		m.ClearHomeCache()
	}

	// Serve cached initial home page when fresh and not explicitly refreshing/paging.
	if cursor == "" && !refresh && !reset {
		m.mu.Lock()
		if len(m.homeCache) > 0 && m.homeLocale == curLocale && time.Since(m.homeCachedAt) < ytHomeCacheTTL {
			items := append([]MediaCard(nil), m.homeCache...)
			next := m.homeNext
			m.mu.Unlock()
			return FeedPage{Items: items, NextCursor: next, HasMore: next != ""}, nil
		}
		m.mu.Unlock()
	}

	// "换一批 / 加载更多" chains the last InnerTube continuation token instead of
	// re-fetching the cold-start home payload.
	if cursor == "" && refresh {
		m.mu.Lock()
		if m.homeLocale == curLocale && m.lastHomeCont != "" {
			cursor = m.lastHomeCont
		}
		m.mu.Unlock()
	}

	var collected []yt.Video
	nextCont := cursor
	for attempt := 0; attempt < ytHomeMaxChainPages; attempt++ {
		p, err := m.svc.Home(ctx, nextCont)
		if err != nil {
			if len(collected) > 0 {
				break
			}
			return FeedPage{}, m.err(err)
		}
		nextCont = strings.TrimSpace(p.Continuation)
		fresh := m.seen.FilterNew(p.Items)
		collected = append(collected, fresh...)
		if len(collected) >= ytHomeMinItems || nextCont == "" {
			break
		}
	}

	spaced := spreadByChannelAndShorts(collected, ytChannelSpreadWin)
	cards := m.cards(spaced)

	m.mu.Lock()
	if nextCont != "" {
		m.lastHomeCont = nextCont
	}
	if q.Cursor == "" && !refresh {
		m.homeCache = append([]MediaCard(nil), cards...)
		m.homeNext = nextCont
		m.homeCachedAt = time.Now()
		m.homeLocale = curLocale
	} else if m.homeLocale == "" {
		m.homeLocale = curLocale
	}
	m.mu.Unlock()

	return FeedPage{Items: cards, NextCursor: nextCont, HasMore: nextCont != ""}, nil
}

// LibrarySection returns one paginated YouTube library section:
// FEhistory (history), WL/VLWL (watch later), LL/VLLL (liked),
// FEplaylist_aggregation (playlists), or FEsubscriptions (subscriptions).
func (m *ytMode) LibrarySection(ctx context.Context, section, cursor string) (FeedPage, error) {
	if !m.svc.HasSession() {
		return FeedPage{}, ErrNeedLogin("登录 YouTube 后查看媒体库")
	}
	if strings.TrimSpace(section) == "" && strings.TrimSpace(cursor) == "" {
		return m.library(ctx, "")
	}
	bid := yt.NormalizeLibraryBrowseID(section)
	if !isKnownYTLibraryBrowseID(bid) {
		if b, cont, cut := strings.Cut(cursor, "|"); cut {
			if nb := yt.NormalizeLibraryBrowseID(b); isKnownYTLibraryBrowseID(nb) {
				bid = nb
				cursor = cont
			}
		}
	}
	if !isKnownYTLibraryBrowseID(bid) {
		return FeedPage{}, errBadRequest("不支持的 YouTube 媒体库分区：" + section)
	}
	var (
		p   yt.FeedPage
		err error
	)
	if bid == yt.BrowseSubs {
		p, err = m.svc.Subscriptions(ctx, cursor)
	} else {
		p, err = m.svc.LibraryFeed(ctx, bid, cursor)
	}
	if err != nil {
		return FeedPage{}, m.err(err)
	}
	return FeedPage{
		Items:      m.cards(p.Items),
		NextCursor: p.Continuation,
		HasMore:    p.Continuation != "",
	}, nil
}

// library is 媒体库: its shelves, or with a shelf's cursor
// ("<browseID>|<continuation>") the next page of that shelf.
func (m *ytMode) library(ctx context.Context, cursor string) (FeedPage, error) {
	if !m.svc.HasSession() {
		return FeedPage{}, ErrNeedLogin("登录 YouTube 后查看媒体库")
	}
	if bid, cont, ok := strings.Cut(cursor, "|"); ok {
		bid = yt.NormalizeLibraryBrowseID(bid)
		var (
			p   yt.FeedPage
			err error
		)
		if bid == yt.BrowseSubs {
			p, err = m.svc.Subscriptions(ctx, cont)
		} else {
			p, err = m.svc.LibraryFeed(ctx, bid, cont)
		}
		if err != nil {
			return FeedPage{}, m.err(err)
		}
		next := ""
		if p.Continuation != "" {
			next = bid + "|" + p.Continuation
		}
		return FeedPage{Items: m.cards(p.Items), NextCursor: next, HasMore: next != ""}, nil
	}
	shelves := make([]Shelf, len(ytLibrary))
	errs := make([]error, len(ytLibrary))
	var wg sync.WaitGroup
	for i, l := range ytLibrary {
		wg.Add(1)
		go func(idx int, item struct{ id, title string }) {
			defer wg.Done()
			var (
				p   yt.FeedPage
				err error
			)
			if item.id == yt.BrowseSubs {
				p, err = m.svc.Subscriptions(ctx, "")
			} else {
				p, err = m.svc.LibraryFeed(ctx, item.id, "")
			}
			errs[idx] = err
			sh := Shelf{ID: item.id, Title: item.title, Aspect: Aspect16x9, Items: m.cards(p.Items)}
			if p.Continuation != "" {
				sh.HasMore, sh.Cursor = true, item.id+"|"+p.Continuation
			}
			shelves[idx] = sh
		}(i, l)
	}
	wg.Wait()
	out := FeedPage{Items: []MediaCard{}}
	for i, sh := range shelves {
		if errs[i] == nil {
			out.Shelves = append(out.Shelves, sh)
		}
	}
	if len(out.Shelves) == 0 {
		return FeedPage{}, m.err(errs[0])
	}
	return out, nil
}

func (m *ytMode) cards(vs []yt.Video) []MediaCard {
	out := make([]MediaCard, 0, len(vs))
	for _, v := range vs {
		if v.ID != "" {
			out = append(out, m.card(v))
		}
	}
	return out
}

// ytImageURL normalizes protocol-relative URLs and returns direct HTTPS URLs
// for public YouTube/Google image CDNs so Kotlin's OkHttpClient loads them
// directly without bottlenecking Go Core's local /api/v1/image proxy.
func (m *ytMode) ytImageURL(raw string) string {
	u := strings.TrimSpace(raw)
	if u == "" {
		return ""
	}
	if strings.HasPrefix(u, "//") {
		u = "https:" + u
	}
	if parsed, err := url.Parse(u); err == nil && (parsed.Scheme == "https" || parsed.Scheme == "http") {
		host := strings.ToLower(parsed.Hostname())
		isPublicYTCDN := host == "i.ytimg.com" || strings.HasSuffix(host, ".ytimg.com") ||
			host == "yt3.ggpht.com" || strings.HasSuffix(host, ".ggpht.com") ||
			host == "yt3.googleusercontent.com" || host == "lh3.googleusercontent.com" ||
			strings.HasSuffix(host, ".googleusercontent.com")
		if isPublicYTCDN && noOverseasProxy(m.e) {
			return u
		}
	}
	return m.e.ImageURL(ModeYouTube, u)
}

func (m *ytMode) card(v yt.Video) MediaCard {
	extra := map[string]any{}
	if v.PlaylistID != "" {
		extra["playlistId"] = v.PlaylistID
	}
	if v.AuthorAvatar != "" {
		extra["authorAvatar"] = m.ytImageURL(v.AuthorAvatar)
	}
	c := MediaCard{
		Source: ModeYouTube, ID: v.ID, Title: v.Title, Author: v.Author, AuthorID: v.ChannelID,
		Subtitle: joinNonEmpty(" · ", v.ViewText, v.PublishText),
		Cover:    m.ytImageURL(v.Cover), CoverFormat: "auto", Aspect: Aspect16x9,
		Badge: v.DurationText, DurationSec: v.DurationSec, ProgressSec: v.ProgressSec, IsLive: v.IsLive, IsVertical: v.IsShort,
		Extra: extra,
	}
	if v.IsLive {
		c.Badge = "直播"
	}
	if v.IsShort {
		c.Aspect = Aspect9x16
	}
	return c
}

func joinNonEmpty(sep string, parts ...string) string {
	var out []string
	for _, p := range parts {
		if p = strings.TrimSpace(p); p != "" {
			out = append(out, p)
		}
	}
	return strings.Join(out, sep)
}

func stringExtra(extra map[string]any, key string) string {
	if extra == nil {
		return ""
	}
	v, _ := extra[key].(string)
	return strings.TrimSpace(v)
}

func (m *ytMode) playlistInfo(d yt.VideoDetail) *PlaylistInfo {
	if d.PlaylistID == "" && len(d.Playlist.Items) == 0 && d.Playlist.Title == "" {
		return nil
	}
	return &PlaylistInfo{
		ID:    d.PlaylistID,
		Title: d.Playlist.Title,
		Items: m.cards(d.Playlist.Items),
	}
}

func (m *ytMode) Detail(ctx context.Context, q DetailQuery) (Detail, error) {
	ctx, cancel := context.WithTimeout(ctx, ytTimeout)
	defer cancel()
	chID := stringExtra(q.Extra, "channelId")
	playlistID := stringExtra(q.Extra, "playlistId")
	var (
		d   yt.VideoDetail
		err error
	)
	if playlistID != "" {
		if pd, ok := m.svc.(yt.PlaylistDetailer); ok {
			d, err = pd.WatchDetailInPlaylist(ctx, q.ID, chID, playlistID)
		} else {
			d, err = m.svc.WatchDetail(ctx, q.ID, chID, true)
		}
	} else {
		d, err = m.svc.WatchDetail(ctx, q.ID, chID, true)
	}
	if err != nil {
		return Detail{}, m.err(err)
	}
	if d.ID == "" {
		d.ID = q.ID
	}
	m.noteComments(d.ID, d.CommentsToken)
	card := m.card(d.Video)
	signed := m.svc.HasSession()
	var tags []string
	for _, ch := range d.Chapters {
		tags = append(tags, ch.Title)
	}
	return Detail{
		Card: card, Description: d.FullDescription, Tags: tags, Year: d.PublishText,
		Routes: []Route{{ID: "route-0", Name: "YouTube", Episodes: []Episode{{
			ID: d.ID, Title: d.Title, DurationSec: d.DurationSec, Extra: map[string]any{},
		}}}},
		Related:    m.cards(d.Related),
		Playlist:   m.playlistInfo(d),
		CanCollect: signed, CanFollow: signed, Followed: d.Subscribed,
	}, nil
}

func (m *ytMode) noteComments(id, token string) {
	if token == "" {
		return
	}
	m.mu.Lock()
	if len(m.comments) > 200 {
		clear(m.comments)
	}
	m.comments[id] = token
	m.mu.Unlock()
}

func (m *ytMode) noteTracking(id string, tr yt.PlaybackTracking) {
	if id == "" || (tr.WatchtimeURL == "" && tr.PlaybackURL == "") {
		return
	}
	m.mu.Lock()
	if len(m.tracking) >= ytTrackingCap {
		clear(m.tracking)
	}
	m.tracking[id] = tr
	m.mu.Unlock()
}

func (m *ytMode) getTracking(id string) (yt.PlaybackTracking, bool) {
	m.mu.Lock()
	defer m.mu.Unlock()
	tr, ok := m.tracking[id]
	return tr, ok
}

func (m *ytMode) Comments(ctx context.Context, id, cursor string) (CommentPage, error) {
	ctx, cancel := context.WithTimeout(ctx, ytTimeout)
	defer cancel()
	token := cursor
	if token == "" {
		m.mu.Lock()
		token = m.comments[id]
		m.mu.Unlock()
		if token == "" {
			d, err := m.svc.WatchDetail(ctx, id, "", true)
			if err != nil {
				return CommentPage{}, m.err(err)
			}
			token = d.CommentsToken
			m.noteComments(id, token)
		}
		if token == "" {
			return CommentPage{Items: []Comment{}}, nil
		}
	}
	p, err := m.svc.Comments(ctx, token)
	if err != nil {
		return CommentPage{}, m.err(err)
	}
	out := CommentPage{Items: make([]Comment, 0, len(p.Items)), NextCursor: p.Continuation, HasMore: p.Continuation != ""}
	for _, c := range p.Items {
		out.Items = append(out.Items, Comment{
			ID: c.ID, Author: c.Author, Avatar: m.ytImageURL(c.Avatar), Text: c.Text,
			TimeText: c.TimeText, LikeCount: parseCountText(c.Likes), ReplyCount: int64(c.ReplyCount),
		})
	}
	return out, nil
}

// parseCountText reads a count as sites print it: 1234, 1.2K, 3.4M, 1.2万.
func parseCountText(s string) int64 {
	s = strings.ReplaceAll(strings.TrimSpace(s), ",", "")
	mult := 1.0
	for suf, f := range map[string]float64{"K": 1e3, "k": 1e3, "M": 1e6, "B": 1e9, "万": 1e4, "亿": 1e8} {
		if strings.HasSuffix(s, suf) {
			s, mult = strings.TrimSuffix(s, suf), f
			break
		}
	}
	f, err := strconv.ParseFloat(strings.TrimSpace(s), 64)
	if err != nil {
		return 0
	}
	return int64(f * mult)
}

func (m *ytMode) Search(ctx context.Context, q, cursor string) (SearchSection, error) {
	ctx, cancel := context.WithTimeout(ctx, ytTimeout)
	defer cancel()
	var lead []MediaCard
	// A pasted link opens its video first.
	if id := yt.ExtractVideoID(q); id != "" && cursor == "" && strings.Contains(q, "youtu") {
		if d, err := m.svc.WatchDetail(ctx, id, "", true); err == nil {
			if d.ID == "" {
				d.ID = id
			}
			lead = append(lead, m.card(d.Video))
		}
	}
	p, err := m.svc.Search(ctx, q, cursor)
	if err != nil {
		if len(lead) > 0 {
			return SearchSection{Items: lead}, nil
		}
		return SearchSection{}, m.err(err)
	}
	return SearchSection{Items: append(lead, m.cards(p.Items)...), NextCursor: p.Continuation}, nil
}

func (m *ytMode) Suggest(ctx context.Context, q string) ([]string, error) {
	return m.svc.Suggest(ctx, q)
}

func (m *ytMode) Image(ctx context.Context, raw string) ([]byte, string, bool, error) {
	b, err := m.svc.Image(ctx, raw)
	if err != nil {
		return nil, "", false, m.err(err)
	}
	return b, "", true, nil
}

func (m *ytMode) Play(ctx context.Context, scope *PlayScope, req PlayRequest) (PlaySession, error) {
	id := yt.ExtractVideoID(req.ID)
	if id == "" {
		id = req.ID
	}
	ws, fromCache := m.getCachedWatch(id)
	if !fromCache {
		wctx, cancel := context.WithTimeout(ctx, ytTimeout)
		var err error
		ws, err = m.svc.Watch(wctx, id)
		cancel()
		if err != nil {
			return PlaySession{}, m.err(err)
		}
		if ws.VideoID == "" {
			ws.VideoID = id
		}
		if ws.PlayabilityErr == "" && ((ws.IsLive && ws.HLSManifestURL != "") || (ws.ServerABRURL != "" && len(ws.UstreamerConfig) > 0)) {
			m.putCachedWatch(id, ws)
		}
	}
	if ws.PlayabilityErr != "" {
		if isBotVerificationReason(ws.PlayabilityErr) {
			return PlaySession{}, &Error{Status: http.StatusForbidden, Code: "youtube_verification", Action: ActionProxy,
				Message: "YouTube 觸發人機驗證，請更換代理節點或稍後重試（重複掃碼登入無法解除此驗證）。"}
		}
		if ws.NeedSignIn {
			if m.svc.HasSession() {
				return PlaySession{}, &Error{Status: http.StatusForbidden, Code: "youtube_restricted", Action: ActionRetry,
					Message: "YouTube 網頁播放器限制了此影片：" + ws.PlayabilityErr}
			}
			return PlaySession{}, ErrNeedLogin("YouTube 提示：" + ws.PlayabilityErr)
		}
		return PlaySession{}, &Error{Status: http.StatusForbidden, Code: "youtube_unavailable", Action: ActionNone,
			Message: "YouTube 提示：" + ws.PlayabilityErr}
	}
	d := ws.Detail
	playlistID := firstNonEmptyString(req.PlaylistID, stringExtra(req.Extra, "playlistId"))
	if playlistID != "" && d.PlaylistID == "" {
		if pd, ok := m.svc.(yt.PlaylistDetailer); ok {
			pctx, pcancel := context.WithTimeout(ctx, 6*time.Second)
			if pdet, perr := pd.WatchDetailInPlaylist(pctx, id, d.ChannelID, playlistID); perr == nil {
				if pdet.PlaylistID != "" || len(pdet.Playlist.Items) > 0 {
					d.PlaylistID = firstNonEmptyString(pdet.PlaylistID, playlistID)
					d.Playlist = pdet.Playlist
				}
				if len(d.Related) == 0 && len(pdet.Related) > 0 {
					d.Related = pdet.Related
				}
			}
			pcancel()
		}
	}
	m.noteComments(id, d.CommentsToken)
	m.noteTracking(id, ws.Tracking)
	signed := m.svc.HasSession()
	relatedCards := m.cards(d.Related)
	s := PlaySession{
		ID: id, Title: d.Title, Author: d.Author, AuthorID: d.ChannelID,
		Cover: m.ytImageURL(d.Cover),
		IsLive: ws.IsLive, IsVertical: d.IsShort, AspectRatio: 16.0 / 9, DurationSec: d.DurationSec,
		Subtitle: joinNonEmpty(" · ", d.ViewText, d.PublishText),
		Actions: PlayActions{
			CanLike: signed, Liked: d.Liked, CanCollect: signed, CanFollow: signed && d.ChannelID != "",
			Followed: d.Subscribed, LikeCount: parseCountText(d.LikesText),
		},
		Qualities: []Quality{}, Routes: []RouteRef{}, Episodes: []Episode{}, Subtitles: []Subtitle{},
		Related:  relatedCards,
		Playlist: m.playlistInfo(d),
	}
	if len(relatedCards) > 0 {
		next := relatedCards[0]
		s.NextCard = &next
	}
	s.SubtitleTracks = m.subtitleTracks(ws.Subtitles)
	s.setVolumeGain(ws.Loudness)
	opts := media.StreamOptions{Headers: m.svc.MediaHeaders(), Client: m.svc.MediaClient(), Loudness: ws.Loudness}
	if ws.IsLive && ws.HLSManifestURL != "" {
		u, err := scope.Stream(ctx, ws.HLSManifestURL, opts, false)
		if err != nil {
			return PlaySession{}, m.err(err)
		}
		s.StreamURL, s.StreamType = u, "hls"
		return s, nil
	}
	if ws.ServerABRURL == "" || len(ws.UstreamerConfig) == 0 {
		return PlaySession{}, ErrUnsupported("没拿到 YouTube 的播放流（可能是受 DRM 保护或受限的视频）")
	}
	wantH, _ := strconv.Atoi(strings.TrimSuffix(strings.ToLower(req.Quality), "p"))
	wantAudio := firstNonEmptyString(req.AudioTrack, req.AudioQuality)
	vf, af := yt.PickFormatsWithAudio(ws.Formats, wantH, wantAudio, m.preferH264, m.allowAV1 && wantH > 1080)
	if vf == nil {
		return PlaySession{}, ErrUnsupported("这个视频没有电视能硬解的画质")
	}
	solved, po, err := m.sign.prepare(ctx, ws)
	if err != nil {
		return PlaySession{}, m.err(err)
	}
	opts.SABR = m.sabrSource(ws, vf, af, solved, po)
	u, err := scope.Stream(ctx, "", opts, !ws.IsLive)
	if err != nil {
		return PlaySession{}, m.err(err)
	}
	s.StreamURL, s.StreamType = u, "hls"
	if vf.Width > 0 && vf.Height > 0 {
		s.AspectRatio = float64(vf.Width) / float64(vf.Height)
		s.IsVertical = vf.Height > vf.Width
	}
	for _, h := range yt.AvailableHeights(ws.Formats, m.allowAV1) {
		s.Qualities = append(s.Qualities, Quality{ID: strconv.Itoa(h), Label: firstNonEmptyString(yt.NativeQualityLabel(ws.Formats, h), yt.QualityLabel(h, 0)), Active: h == vf.Res()})
	}
	m.populateAudioTracks(&s, ws.Formats, af)
	s.Subtitles = m.subtitles(scope, ws.Subtitles)
	return s, nil
}

func (m *ytMode) populateAudioTracks(s *PlaySession, formats []yt.Format, activeAudio *yt.Format) {
	tracks := yt.AvailableAudioTracks(formats)
	if len(tracks) == 0 {
		return
	}
	activeID := ""
	if activeAudio != nil {
		activeID = activeAudio.AudioTrackID
	}
	s.AudioTracks = make([]AudioTrack, 0, len(tracks))
	s.AudioQualities = make([]Quality, 0, len(tracks))
	for _, tr := range tracks {
		active := activeID != "" && tr.ID == activeID
		at := AudioTrack{
			ID:           tr.ID,
			Label:        tr.Name,
			IsDefault:    tr.IsDefault,
			IsOriginal:   tr.IsOriginal,
			IsAutoDubbed: tr.IsAutoDubbed,
			Active:       active,
		}
		s.AudioTracks = append(s.AudioTracks, at)
		s.AudioQualities = append(s.AudioQualities, Quality{ID: tr.ID, Label: tr.Name, Active: active})
		if active {
			cp := at
			s.AudioTrack = &cp
		}
	}
	if s.AudioTrack == nil && len(s.AudioTracks) > 0 {
		s.AudioTracks[0].Active = true
		s.AudioQualities[0].Active = true
		cp := s.AudioTracks[0]
		s.AudioTrack = &cp
	}
}

func (m *ytMode) subtitleTracks(tracks []yt.SubtitleTrack) []SubtitleTrackInfo {
	if len(tracks) == 0 {
		return nil
	}
	tlang := yt.SubtitleTargetLang(m.svc.Locale().Code)
	out := make([]SubtitleTrackInfo, 0, len(tracks))
	for i, tr := range tracks {
		if strings.TrimSpace(tr.BaseURL) == "" {
			continue
		}
		id := strings.TrimSpace(tr.ID)
		if id == "" {
			id = "yt-" + strconv.Itoa(i)
		}
		label := strings.TrimSpace(tr.Name)
		if label == "" {
			label = tr.Lang
		}
		info := SubtitleTrackInfo{
			ID:              id,
			Label:           label,
			LanguageCode:    tr.Lang,
			BaseURL:         tr.BaseURL,
			JSON3URL:        yt.BuildSubtitleURL(tr.BaseURL, "json3", ""),
			VTTURL:          yt.BuildSubtitleURL(tr.BaseURL, "vtt", ""),
			TargetLang:      tlang,
			IsAutoGenerated: tr.Auto,
			IsTranslatable:  tr.IsTranslatable,
		}
		if tr.IsTranslatable && tlang != "" {
			info.TranslatedJSON3URL = yt.BuildSubtitleURL(tr.BaseURL, "json3", tlang)
			info.TranslatedVTTURL = yt.BuildSubtitleURL(tr.BaseURL, "vtt", tlang)
		}
		out = append(out, info)
	}
	return out
}

// Report syncs TV playback progress back to YouTube's cloud watch history via
// InnerTube's videostatsWatchtimeUrl / videostatsPlaybackUrl.
func (m *ytMode) Report(ctx context.Context, p ProgressReport) error {
	return m.ReportWatchtime(ctx, p.ID, float64(p.PositionSec), float64(p.DurationSec), !p.Finished)
}

// ReportWatchtime sends a watchtime sync ping for videoID to YouTube.
func (m *ytMode) ReportWatchtime(ctx context.Context, videoID string, posSec, durSec float64, playing bool) error {
	if !m.svc.HasSession() {
		return nil
	}
	id := yt.ExtractVideoID(videoID)
	if id == "" {
		id = strings.TrimSpace(videoID)
	}
	if id == "" {
		return nil
	}
	tr, ok := m.getTracking(id)
	if !ok {
		tr = yt.PlaybackTracking{
			PlaybackURL:  "https://www.youtube.com/api/stats/playback?docid=" + url.QueryEscape(id),
			WatchtimeURL: "https://www.youtube.com/api/stats/watchtime?docid=" + url.QueryEscape(id),
		}
	}
	return m.svc.ReportWatchtime(ctx, tr, id, posSec, durSec, playing)
}

// sabrSource is ws's SABR stream in the formats picked, signed as prepare
// signed it, its later signing (a fresh poToken, a redirect's n, a reload)
// through the same chooser.
func (m *ytMode) sabrSource(ws *yt.WatchSession, vf, af *yt.Format, solved string, po []byte) *media.SABRSource {
	var mu sync.Mutex
	jsURL := ws.PlayerJSURL
	src := &media.SABRSource{
		VideoID: ws.VideoID, StreamingURL: solved, UstreamerConfig: ws.UstreamerConfig, PoToken: po,
		ClientNameID: 1, ClientVersion: ws.ClientVersion, Video: ytSABRTrack(*vf),
		Duration: time.Duration(ws.Detail.DurationSec) * time.Second, Live: ws.IsLive,
		OnMintPo: func(ctx context.Context) ([]byte, error) { return m.sign.mintPo(ctx, ws.VideoID) },
		OnSolveN: func(ctx context.Context, origN string) (string, error) {
			mu.Lock()
			js := jsURL
			mu.Unlock()
			return m.sign.solveN(ctx, js, origN)
		},
		OnReload: func(ctx context.Context, _ string) (media.SABRReloadResult, error) {
			nws, err := m.svc.Watch(ctx, ws.VideoID)
			if err != nil {
				return media.SABRReloadResult{}, err
			}
			if nws.VideoID == "" {
				nws.VideoID = ws.VideoID
			}
			nu, np, err := m.sign.prepare(ctx, nws)
			if err != nil {
				return media.SABRReloadResult{}, err
			}
			if nws.PlayerJSURL != "" {
				mu.Lock()
				jsURL = nws.PlayerJSURL
				mu.Unlock()
			}
			return media.SABRReloadResult{StreamingURL: nu, UstreamerConfig: nws.UstreamerConfig, PoToken: np}, nil
		},
	}
	if af != nil {
		at := ytSABRTrack(*af)
		src.Audio = &at
	}
	return src
}

func ytSABRTrack(f yt.Format) media.SABRTrack {
	return media.SABRTrack{
		Itag: f.Itag, LastModified: f.LastModified, Xtags: f.Xtags, MimeType: f.MimeType, Codecs: f.Codecs,
		Width: f.Width, Height: f.Height, FPS: f.FPS, Bitrate: f.Bitrate, AudioChannels: f.AudioChannels,
		AudioTrackID: f.AudioTrackID, IsHDR: f.IsHDR, IsDRC: f.IsDRC,
	}
}

func isChineseLang(lang string) bool {
	return strings.HasPrefix(strings.ToLower(strings.TrimSpace(lang)), "zh")
}

// subtitles registers every caption track, and before them 中英双语: the
// best track (a human Chinese one, else English, else any) with its
// Chinese translation over it, unless it is Chinese already.
func (m *ytMode) subtitles(scope *PlayScope, tracks []yt.SubtitleTrack) []Subtitle {
	out := []Subtitle{}
	if len(tracks) == 0 {
		return out
	}
	cues := make([]func(context.Context) ([]yt.SubtitleCue, error), len(tracks))
	for i, tr := range tracks {
		var mu sync.Mutex
		var got []yt.SubtitleCue // kept once fetched: the plain and the bilingual track share it
		cues[i] = func(ctx context.Context) ([]yt.SubtitleCue, error) {
			mu.Lock()
			defer mu.Unlock()
			if got != nil {
				return got, nil
			}
			cs, err := m.svc.FetchSubtitles(ctx, tr)
			if err == nil {
				got = cs
			}
			return cs, err
		}
	}
	targetLang := yt.SubtitleTargetLang(m.svc.Locale().Code)
	if targetLang == "" {
		targetLang = "zh-Hant"
	}
	best := ytPickTrack(tracks)
	if tr := tracks[best]; !isChineseLang(tr.Lang) {
		fetch := cues[best]
		bi := Subtitle{ID: "zh-bilingual", Label: "中英双语", Lang: targetLang, Format: "vtt", Bilingual: true}
		bi.URL = scope.Subtitle("vtt", func(ctx context.Context) (string, error) {
			cs, err := fetch(ctx)
			if err != nil {
				return "", m.err(err)
			}
			tcs, err := m.svc.TranslateSubtitles(ctx, cs, targetLang)
			if err != nil || len(tcs) != len(cs) {
				return ytVTT(cs, nil), nil // the original rather than nothing
			}
			return ytVTT(cs, tcs), nil
		})
		out = append(out, bi)
	}
	for i, tr := range tracks {
		label := tr.Name
		if label == "" {
			label = tr.Lang
		}
		if tr.Auto && !strings.Contains(label, "自动") && !strings.Contains(label, "自動") {
			label += "（自动生成）"
		}
		fetch := cues[i]
		out = append(out, Subtitle{
			ID: "yt-" + strconv.Itoa(i), Label: label, Lang: tr.Lang, Format: "vtt",
			URL: scope.Subtitle("vtt", func(ctx context.Context) (string, error) {
				cs, err := fetch(ctx)
				if err != nil {
					return "", m.err(err)
				}
				return ytVTT(cs, nil), nil
			}),
		})
	}
	return out
}

// ytPickTrack is the track to translate, as the desktop picks it.
func ytPickTrack(tracks []yt.SubtitleTrack) int {
	for _, want := range []func(yt.SubtitleTrack) bool{
		func(t yt.SubtitleTrack) bool { return !t.Auto && isChineseLang(t.Lang) },
		func(t yt.SubtitleTrack) bool { return !t.Auto && strings.HasPrefix(strings.ToLower(t.Lang), "en") },
		func(t yt.SubtitleTrack) bool { return !t.Auto },
	} {
		for i, t := range tracks {
			if want(t) {
				return i
			}
		}
	}
	return 0
}

// ytVTT writes cues as WebVTT; with translated (aligned with cues) each cue
// shows its translation over the original.
func ytVTT(cues, translated []yt.SubtitleCue) string {
	var b strings.Builder
	b.WriteString("WEBVTT\n\n")
	for i, c := range cues {
		text := strings.TrimSpace(c.Text)
		if translated != nil {
			if t := strings.TrimSpace(translated[i].Translated); t != "" && t != text {
				text = t + "\n" + text
			}
		}
		if text == "" {
			continue
		}
		fmt.Fprintf(&b, "%s --> %s\n%s\n\n", vttStamp(c.Start), vttStamp(c.End), text)
	}
	return b.String()
}

func vttStamp(d time.Duration) string {
	ms := d.Milliseconds()
	return fmt.Sprintf("%02d:%02d:%02d.%03d", ms/3600000, ms/60000%60, ms/1000%60, ms%1000)
}

func (m *ytMode) Interact(ctx context.Context, in Interaction) (PlayActions, error) {
	if !m.svc.HasSession() {
		return PlayActions{}, ErrNeedLogin("登录 YouTube 后才能点赞、订阅")
	}
	ctx, cancel := context.WithTimeout(ctx, ytTimeout)
	defer cancel()
	act := PlayActions{CanLike: true, CanCollect: true, CanFollow: true}
	var err error
	switch in.Action {
	case "like":
		err = m.svc.SetLiked(ctx, in.ID, in.On)
		act.Liked = in.On
	case "follow":
		ch := in.AuthorID
		if ch == "" {
			d, derr := m.svc.WatchDetail(ctx, in.ID, "", false)
			if derr != nil {
				return PlayActions{}, m.err(derr)
			}
			ch = d.ChannelID
		}
		if ch == "" {
			return PlayActions{}, errBadRequest("缺少频道")
		}
		err = m.svc.SetSubscribed(ctx, ch, in.On)
		act.Followed = in.On
	case "collect":
		if !in.On {
			return PlayActions{}, ErrUnsupported("YouTube 的稍后观看暂不能在电视上移除")
		}
		err = m.svc.AddToWatchLater(ctx, in.ID)
		act.Collected = true
	default:
		return PlayActions{}, ErrUnsupported("YouTube 没有这个操作：" + in.Action)
	}
	if err != nil {
		return PlayActions{}, m.err(err)
	}
	return act, nil
}

func (m *ytMode) Auth(ctx context.Context) AuthState {
	signed := m.svc.HasSession()
	acc := m.svc.CurrentAccount()
	if signed && (acc.Avatar == "" || acc.MembershipTier == "" || acc.Name == "") {
		actx, cancel := context.WithTimeout(ctx, ytAuthHydrateBudget)
		if fresh, err := m.svc.Account(actx); err == nil {
			if fresh.Name != "" {
				acc.Name = fresh.Name
			}
			if fresh.Handle != "" {
				acc.Handle = fresh.Handle
			}
			if fresh.Avatar != "" {
				acc.Avatar = fresh.Avatar
			}
			if fresh.MembershipTier != "" {
				acc.MembershipTier = fresh.MembershipTier
			}
		}
		cancel()
	}
	tier := acc.MembershipTier
	if signed && tier == "" {
		tier = yt.MembershipFree
	}
	return AuthState{
		SignedIn:       signed,
		Account:        acc.Name,
		CanQR:          true,
		AccountName:    acc.Name,
		Handle:         acc.Handle,
		AvatarURL:      m.ytImageURL(acc.Avatar),
		MembershipTier: tier,
	}
}

func (m *ytMode) QRStart(ctx context.Context) (QRStart, error) {
	ctx, cancel := context.WithTimeout(ctx, ytTimeout)
	defer cancel()
	code, err := m.svc.StartDeviceLogin(ctx)
	if err != nil {
		return QRStart{}, m.err(err)
	}
	sid := "yt-" + randHex(8)
	m.mu.Lock()
	m.devCodes = map[string]string{sid: code.DeviceCode} // one login at a time
	m.mu.Unlock()
	return QRStart{
		SessionID: sid, QRURL: code.ActivateURL, UserCode: code.UserCode, VerificationURL: code.VerificationURL,
		ExpiresInSec: code.ExpiresIn, PollIntervalSec: code.Interval,
		Hint: "用手机扫码，或在手机/电脑上打开 " + code.VerificationURL + " 输入代码 " + code.UserCode,
	}, nil
}

func (m *ytMode) QRPoll(ctx context.Context, sid string) (QRPoll, error) {
	m.mu.Lock()
	dc := m.devCodes[sid]
	m.mu.Unlock()
	if dc == "" {
		return QRPoll{Status: QRExpired, Message: "登录已失效，请重新开始"}, nil
	}
	ctx, cancel := context.WithTimeout(ctx, ytTimeout)
	defer cancel()
	r, err := m.svc.PollDeviceLogin(ctx, dc)
	if err != nil {
		return QRPoll{}, m.err(err)
	}
	switch r.Status {
	case yt.DeviceAuthSuccess:
		m.mu.Lock()
		delete(m.devCodes, sid)
		m.mu.Unlock()
		return QRPoll{Status: QRConfirmed, Account: r.Account.Name, Message: r.Message}, nil
	case yt.DeviceAuthSlowDown:
		return QRPoll{Status: QRWaiting, Message: r.Message, SlowDown: true}, nil
	case yt.DeviceAuthExpired:
		return QRPoll{Status: QRExpired, Message: r.Message}, nil
	case yt.DeviceAuthDenied:
		return QRPoll{Status: QRFailed, Message: r.Message}, nil
	}
	return QRPoll{Status: QRWaiting, Message: r.Message}, nil
}

func (m *ytMode) Logout(context.Context) error {
	m.ClearHomeCache()
	return m.svc.Logout()
}

func (m *ytMode) Recent(ctx context.Context) ([]hub.Item, error) {
	if !m.svc.HasSession() {
		return nil, nil
	}
	p, err := m.svc.LibraryFeed(ctx, yt.BrowseHistory, "")
	if err != nil {
		return nil, err
	}
	out := make([]hub.Item, 0, len(p.Items))
	for _, v := range p.Items {
		if v.ID != "" {
			out = append(out, hub.Item{
				Source: hubSource(ModeYouTube), ID: v.ID, Title: v.Title, Author: v.Author, Cover: v.Cover,
				Live: v.IsLive, Duration: time.Duration(v.DurationSec) * time.Second,
			})
		}
	}
	return out, nil
}

func (m *ytMode) SetProxy(raw string) error { return m.svc.SetProxy(strings.TrimSpace(raw)) }

func (m *ytMode) Trim() {
	m.ClearHomeCache()
	m.mu.Lock()
	clear(m.comments)
	clear(m.tracking)
	clear(m.watchCache)
	m.mu.Unlock()
}
