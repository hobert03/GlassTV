package yt

import (
	"fmt"
	"net/url"
	"os"
	"strings"
)

const (
	LocaleZhHK    = "zh-HK"
	LocaleZhTW    = "zh-TW"
	LocaleZhCN    = "zh-CN"
	LocaleEn      = "en"
	DefaultLocale = LocaleZhHK
)

// LocaleProfile maps a GlassTV UI locale code to YouTube InnerTube client
// parameters, HTTP Accept-Language header, and caption translation target.
type LocaleProfile struct {
	Code               string `json:"locale"`
	HL                 string `json:"hl"`
	GL                 string `json:"gl"`
	AcceptLanguage     string `json:"acceptLanguage"`
	SubtitleTargetLang string `json:"tlang"`
}

var localeProfiles = map[string]LocaleProfile{
	LocaleZhHK: {
		Code:               LocaleZhHK,
		HL:                 "zh-HK",
		GL:                 "HK",
		AcceptLanguage:     "zh-HK,zh-TW;q=0.9,en;q=0.8",
		SubtitleTargetLang: "zh-Hant",
	},
	LocaleZhTW: {
		Code:               LocaleZhTW,
		HL:                 "zh-TW",
		GL:                 "TW",
		AcceptLanguage:     "zh-TW,zh-HK;q=0.9,en;q=0.8",
		SubtitleTargetLang: "zh-Hant",
	},
	LocaleZhCN: {
		Code:               LocaleZhCN,
		HL:                 "zh-CN",
		GL:                 "HK",
		AcceptLanguage:     "zh-CN,zh;q=0.9,en;q=0.8",
		SubtitleTargetLang: "zh-Hans",
	},
	LocaleEn: {
		Code:               LocaleEn,
		HL:                 "en",
		GL:                 "US",
		AcceptLanguage:     "en-US,en;q=0.9",
		SubtitleTargetLang: "en",
	},
}

// ParseLocale normalizes a user-supplied locale string (e.g. "zh_hk", "en-US")
// to a supported LocaleProfile. Returns ok=false for unsupported values.
func ParseLocale(raw string) (LocaleProfile, bool) {
	s := strings.TrimSpace(strings.ReplaceAll(raw, "_", "-"))
	if s == "" {
		return LocaleProfile{}, false
	}
	low := strings.ToLower(s)
	switch low {
	case "zh-hk", "zh-hant-hk":
		return localeProfiles[LocaleZhHK], true
	case "zh-tw", "zh-hant", "zh-hant-tw":
		return localeProfiles[LocaleZhTW], true
	case "zh-cn", "zh-hans", "zh-hans-cn", "zh-sg":
		return localeProfiles[LocaleZhCN], true
	case "en", "en-us", "en-gb":
		return localeProfiles[LocaleEn], true
	default:
		if strings.HasPrefix(low, "en-") {
			return localeProfiles[LocaleEn], true
		}
		return LocaleProfile{}, false
	}
}

// ResolveLocale returns the LocaleProfile for code, falling back to
// DefaultLocale (zh-HK) when code is empty or unrecognized.
func ResolveLocale(code string) LocaleProfile {
	if p, ok := ParseLocale(code); ok {
		return p
	}
	return localeProfiles[DefaultLocale]
}

// EnvLocale resolves the initial locale from GLASSTV_LOCALE or TVCORE_LOCALE,
// falling back to DefaultLocale (zh-HK).
func EnvLocale() string {
	for _, key := range []string{"GLASSTV_LOCALE", "TVCORE_LOCALE"} {
		if p, ok := ParseLocale(os.Getenv(key)); ok {
			return p.Code
		}
	}
	return DefaultLocale
}

// SubtitleTargetLang returns the YouTube timedtext tlang parameter for the
// given locale code (zh-HK/zh-TW -> zh-Hant, zh-CN -> zh-Hans, en -> en).
func SubtitleTargetLang(localeCode string) string {
	return ResolveLocale(localeCode).SubtitleTargetLang
}

// BuildSubtitleURL returns baseURL with fmt (defaulting to "json3") and
// optional tlang query parameters cleanly applied while preserving existing
// signed query parameters.
func BuildSubtitleURL(baseURL, fmtParam, tlang string) string {
	raw := strings.TrimSpace(baseURL)
	if raw == "" {
		return ""
	}
	if fmtParam == "" {
		fmtParam = "json3"
	}
	u, err := url.Parse(raw)
	if err != nil {
		sep := "?"
		if strings.Contains(raw, "?") {
			sep = "&"
		}
		out := raw + sep + "fmt=" + url.QueryEscape(fmtParam)
		if tlang != "" {
			out += "&tlang=" + url.QueryEscape(tlang)
		}
		return out
	}
	q := u.Query()
	q.Set("fmt", fmtParam)
	if strings.TrimSpace(tlang) != "" {
		q.Set("tlang", strings.TrimSpace(tlang))
	} else {
		q.Del("tlang")
	}
	u.RawQuery = q.Encode()
	return u.String()
}

// SupportedLocales returns the canonical list of supported locale codes.
func SupportedLocales() []string {
	return []string{LocaleZhHK, LocaleZhTW, LocaleZhCN, LocaleEn}
}

func errUnsupportedLocale(raw string) error {
	return fmt.Errorf("yt: unsupported locale %q (supported: %s)", raw, strings.Join(SupportedLocales(), ", "))
}
