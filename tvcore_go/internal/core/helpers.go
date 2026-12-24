package core

import "strings"

func firstNonEmptyString(values ...string) string {
	for _, v := range values {
		if s := strings.TrimSpace(v); s != "" {
			return s
		}
	}
	return ""
}

var qualityRank = map[string]int{
	"4k":    6,
	"2160p": 6,
	"1440p": 5,
	"1080p": 4,
	"720p":  3,
	"540p":  2,
	"480p":  1,
	"360p":  0,
	"auto":  9,
}
