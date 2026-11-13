.pragma library

// h:mm:ss (no leading zero on hours), floored -- the reader footer and the library rows use the same format so
// they read identically (see RsvpEngine::estimateResume).
function duration(totalSeconds) {
    const s = Math.max(0, Math.floor(totalSeconds))
    const hours = Math.floor(s / 3600)
    const minutes = Math.floor((s % 3600) / 60)
    const seconds = s % 60
    return hours + ":" + String(minutes).padStart(2, "0") + ":" + String(seconds).padStart(2, "0")
}

// "1 h 12 min" / "12 min" / "40 s": the short form for cards and estimates.
function shortDuration(totalSeconds) {
    const s = Math.max(0, Math.round(totalSeconds))
    if (s < 60) return s + " s"
    const m = Math.round(s / 60)
    if (m < 60) return m + " min"
    const h = Math.floor(m / 60)
    return m % 60 === 0 ? h + " h" : h + " h " + (m % 60) + " min"
}

// Thousands-grouped integer, always a comma (the UI is untranslated English).
function count(n) {
    return Math.floor(n).toString().replace(/\B(?=(\d{3})+(?!\d))/g, ",")
}

// What kind of thing a library row is, for its icon tile and the filter chips: "book" (has a table of contents,
// or came from an .epub/.docx), "article" (a web page) or "text" (pasted).
function kind(sourceUrl, chaptersJson) {
    const src = (sourceUrl || "").toLowerCase()
    if ((chaptersJson || "").length > 2 || /\.(epub|docx)$/.test(src)) return "book"
    if (src.startsWith("http://") || src.startsWith("https://")) return "article"
    if (src.startsWith("file:") || src.startsWith("/")) return "book"
    return "text"
}

function host(url) {
    const m = /^https?:\/\/(?:www\.)?([^\/]+)/i.exec(url || "")
    return m ? m[1] : ""
}

function parseChapters(json) {
    try { return JSON.parse(json || "[]") } catch (e) { return [] }
}
