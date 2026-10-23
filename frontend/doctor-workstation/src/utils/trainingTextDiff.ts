export interface TextSegment { text: string; different: boolean }

/** Literal differences only. Clinical equivalence is assessed separately by the evidence review. */
export function textDifference(text: string, other: string): TextSegment[] {
  if (!text) return []
  if (text === other) return [{ text, different: false }]
  const tokenize = (s: string) => s.match(/[A-Za-z0-9_.]+|\s+|[^\s]/gu) || []
  const a = tokenize(text), b = tokenize(other)
  let start = 0, end = 0
  while (start < a.length && start < b.length && a[start] === b[start]) start++
  while (end < a.length - start && end < b.length - start && a[a.length - 1 - end] === b[b.length - 1 - end]) end++
  const aa = a.slice(start, a.length - end), bb = b.slice(start, b.length - end)
  const same = new Set<number>()
  // Bound allocation for long teacher notes; still preserve exact shared prefixes and suffixes.
  if (aa.length * bb.length <= 500_000) {
    const cols = bb.length + 1
    const dp = new Uint16Array((aa.length + 1) * cols)
    for (let i = aa.length - 1; i >= 0; i--) {
      for (let j = bb.length - 1; j >= 0; j--) {
        dp[i * cols + j] = aa[i] === bb[j] ? dp[(i + 1) * cols + j + 1] + 1 : Math.max(dp[(i + 1) * cols + j], dp[i * cols + j + 1])
      }
    }
    let i = 0, j = 0
    while (i < aa.length && j < bb.length) {
      if (aa[i] === bb[j]) { same.add(start + i); i++; j++ }
      else if (dp[(i + 1) * cols + j] >= dp[i * cols + j + 1]) i++
      else j++
    }
  }
  const segments: TextSegment[] = []
  a.forEach((part, i) => {
    const different = i >= start && i < a.length - end && !same.has(i) && !!part.trim()
    const last = segments[segments.length - 1]
    if (last?.different === different) last.text += part
    else segments.push({ text: part, different })
  })
  return segments
}

/** Only literal, validated quotes are marked. Vue interpolates the resulting text without interpreting HTML. */
export function quoteHighlights(text: string, quotes: string[]): TextSegment[] {
  const marks = new Uint8Array(text.length)
  for (const quote of quotes.filter(Boolean)) {
    let at = text.indexOf(quote)
    while (at >= 0) {
      marks.fill(1, at, at + quote.length)
      at = text.indexOf(quote, at + quote.length)
    }
  }
  const segments: TextSegment[] = []
  for (let i = 0; i < text.length; i++) {
    const different = marks[i] === 1
    const last = segments[segments.length - 1]
    if (last?.different === different) last.text += text[i]
    else segments.push({ text: text[i], different })
  }
  return segments
}
