import { useEffect, useRef, useImperativeHandle, forwardRef } from 'react'
import { Terminal as XTerm } from 'xterm'
import { FitAddon } from 'xterm-addon-fit'
import { useTheme } from '../hooks/useTheme.jsx'
import 'xterm/css/xterm.css'

const Terminal = forwardRef(({ onInput, isRunning = false }, ref) => {
  const terminalRef = useRef(null)
  const xtermRef = useRef(null)
  const fitAddonRef = useRef(null)
  const lineBufferRef = useRef('')
  const { theme } = useTheme()

  const onInputRef = useRef(onInput)
  useEffect(() => {
    onInputRef.current = onInput
  }, [onInput])

  const isRunningRef = useRef(isRunning)
  useEffect(() => {
    isRunningRef.current = isRunning
    if (!isRunning) {
      lineBufferRef.current = ''
    }
  }, [isRunning])

  useImperativeHandle(ref, () => ({
    write: (data) => {
      xtermRef.current?.write(data)
    },
    clear: () => {
      lineBufferRef.current = ''
      if (xtermRef.current) {
        xtermRef.current.write('\x1b[2J\x1b[H')
        xtermRef.current.clear()
      }
    },
    fit: () => {
      fitAddonRef.current?.fit()
    },
    focus: () => {
      xtermRef.current?.focus()
    },
  }))

  useEffect(() => {
    if (!terminalRef.current) return

    const term = new XTerm({
      cursorBlink: true,
      theme: {
        background: '#0F172A',
        foreground: '#F8FAFC',
        cursor: '#8B5CF6',
        selectionBackground: 'rgba(255, 255, 255, 0.1)',
      },
      fontFamily: "'JetBrains Mono', monospace",
      fontSize: 14,
      convertEol: true,
    })

    const fitAddon = new FitAddon()
    term.loadAddon(fitAddon)
    term.open(terminalRef.current)
    fitAddon.fit()

    xtermRef.current = term
    fitAddonRef.current = fitAddon

    term.attachCustomKeyEventHandler((event) => {
      if (event.type !== 'keydown') return true

      const isModifier = event.ctrlKey || event.metaKey
      if (isModifier && event.key.toLowerCase() === 'v') {
        if (event.shiftKey && navigator.clipboard?.readText) {
          navigator.clipboard.readText().then((text) => {
            if (text) term.paste(text)
          }).catch(() => {})
        }
        return false
      }

      if (isModifier && event.key.toLowerCase() === 'c' && term.hasSelection()) {
        navigator.clipboard?.writeText(term.getSelection()).catch(() => {})
        term.clearSelection()
        return false
      }

      return true
    })

    // Docker runs with -i (piped stdin, no PTY), so we echo typed input locally,
    // handle backspace editing, and submit each completed line with \n on Enter.
    const disposable = term.onData((data) => {
      if (!isRunningRef.current) return

      let i = 0
      while (i < data.length) {
        const ch = data[i]
        if (ch === '\r' || ch === '\n') {
          if (ch === '\r' && data[i + 1] === '\n') {
            i++
          }
          term.write('\r\n')
          const line = lineBufferRef.current + '\n'
          lineBufferRef.current = ''
          onInputRef.current?.(line)
        } else if (ch === '\x7f' || ch === '\b') {
          if (lineBufferRef.current.length > 0) {
            lineBufferRef.current = lineBufferRef.current.slice(0, -1)
            term.write('\b \b')
          }
        } else if (ch === '\x03') {
          lineBufferRef.current = ''
          term.write('^C\r\n')
        } else if (ch >= ' ' || ch === '\t') {
          lineBufferRef.current += ch
          term.write(ch)
        }
        i++
      }
    })

    const handleResize = () => {
      fitAddon.fit()
    }
    window.addEventListener('resize', handleResize)

    return () => {
      disposable.dispose()
      window.removeEventListener('resize', handleResize)
      term.dispose()
    }
  }, [])

  useEffect(() => {
    if (!xtermRef.current) return
    xtermRef.current.options.theme = {
      background: theme === 'dark' ? '#000000' : '#E2E8F0',
      foreground: theme === 'dark' ? '#F1F5F9' : '#0F172A',
      cursor: '#8B5CF6',
      selectionBackground: theme === 'dark' ? 'rgba(255, 255, 255, 0.1)' : 'rgba(0, 0, 0, 0.1)',
    }
  }, [theme])

  return (
    <div
      onClick={() => xtermRef.current?.focus()}
      className="h-full w-full overflow-hidden relative cursor-text"
      style={{ backgroundColor: theme === 'dark' ? '#000000' : '#E2E8F0' }}
    >
      <style>{`
        .xterm-viewport::-webkit-scrollbar {
          width: 10px;
        }
        .xterm-viewport::-webkit-scrollbar-track {
          background: transparent;
        }
        .xterm-viewport::-webkit-scrollbar-thumb {
          background: var(--text-muted);
          border-radius: 5px;
          opacity: 0.4;
        }
        .xterm-viewport::-webkit-scrollbar-thumb:hover {
          opacity: 0.6;
        }
        .xterm-screen {
          padding-left: 16px;
          padding-top: 16px;
        }
      `}</style>
      <div ref={terminalRef} className="h-full w-full" />
    </div>
  )
})

Terminal.displayName = 'Terminal'

export default Terminal
