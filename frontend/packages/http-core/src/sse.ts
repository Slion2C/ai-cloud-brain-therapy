export type StreamErrorKind = 'network' | 'http' | 'protocol' | 'business'

export class StreamRequestError extends Error {
  readonly kind: StreamErrorKind
  readonly status?: number
  readonly cause?: unknown

  constructor(kind: StreamErrorKind, message: string, status?: number, cause?: unknown) {
    super(message)
    this.name = 'StreamRequestError'
    this.kind = kind
    this.status = status
    this.cause = cause
  }
}

export interface SseEvent {
  event: string
  data: string
}

export interface ParseSseStreamOptions<TEvent extends SseEvent = SseEvent> {
  allowedEvents?: readonly string[]
  onEvent: (event: TEvent) => void
}

/**
 * Parse a Fetch ReadableStream as SSE events, handling chunk boundaries,
 * CRLF lines, multi-line data fields and UTF-8 split across chunks.
 */
export async function parseSseStream<TEvent extends SseEvent = SseEvent>(
  body: ReadableStream<Uint8Array> | null | undefined,
  options: ParseSseStreamOptions<TEvent>,
): Promise<void> {
  const reader = body?.getReader()
  if (!reader) throw new Error('响应体不可读')

  const decoder = new TextDecoder()
  let buffer = ''
  let currentEvent = ''
  let dataLines: string[] = []

  const dispatchEvent = () => {
    if (!currentEvent && dataLines.length === 0) return
    if (!currentEvent) {
      throw new StreamRequestError('protocol', '流式响应协议异常：事件缺少 event 字段')
    }
    if (options.allowedEvents && !options.allowedEvents.includes(currentEvent)) {
      throw new StreamRequestError('protocol', `流式响应协议异常：不支持的事件 ${currentEvent}`)
    }
    options.onEvent({ event: currentEvent, data: dataLines.join('\n') } as TEvent)
    currentEvent = ''
    dataLines = []
  }

  const processLine = (rawLine: string) => {
    const line = rawLine.endsWith('\r') ? rawLine.slice(0, -1) : rawLine
    if (line === '') {
      dispatchEvent()
      return
    }
    if (line.startsWith(':')) return

    const separator = line.indexOf(':')
    const field = separator >= 0 ? line.slice(0, separator) : line
    let value = separator >= 0 ? line.slice(separator + 1) : ''
    if (value.startsWith(' ')) value = value.slice(1)

    if (field === 'event') currentEvent = value.trim()
    if (field === 'data') dataLines.push(value)
  }

  const processText = (text: string) => {
    buffer += text
    let lineEnd = buffer.indexOf('\n')
    while (lineEnd >= 0) {
      processLine(buffer.slice(0, lineEnd))
      buffer = buffer.slice(lineEnd + 1)
      lineEnd = buffer.indexOf('\n')
    }
  }

  try {
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      processText(decoder.decode(value, { stream: true }))
    }
    processText(decoder.decode())
    if (buffer) {
      processLine(buffer)
      buffer = ''
    }
    dispatchEvent()
  } finally {
    reader.releaseLock()
  }
}
