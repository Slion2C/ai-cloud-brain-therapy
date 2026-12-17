import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { dirname, resolve } from 'node:path'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')

test('canonical tokens define OKLCH semantic variables and repaired aliases', () => {
  const css = readFileSync(resolve(root, 'src/tokens.css'), 'utf8')
  for (const name of ['--bg', '--surface', '--accent', '--warning', '--warning-soft', '--danger', '--success', '--surface-muted']) {
    assert.match(css, new RegExp(`${name}\\s*:`), `missing ${name}`)
  }
  assert.match(css, /oklch\(/)
  assert.match(css, /--warn:\s*var\(--warning\)/)
})

test('all app themes are exported through the shared tokens package', () => {
  for (const theme of ['doctor', 'patient', 'landing']) {
    const css = readFileSync(resolve(root, `src/themes/${theme}.css`), 'utf8')
    assert.ok(css.length > 100, `${theme} theme should not be empty`)
  }
})

test('shared Element Plus overrides include drawer and dark-mode fixes', () => {
  const scss = readFileSync(resolve(root, 'src/element-overrides.scss'), 'utf8')
  assert.match(scss, /--el-color-primary:\s*var\(--accent\)/)
  assert.match(scss, /\.el-drawer__body/)
  assert.match(scss, /\.dark\s*\{/)
})
