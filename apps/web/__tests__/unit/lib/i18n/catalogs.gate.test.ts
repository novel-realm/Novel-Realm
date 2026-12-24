import { execFileSync } from 'node:child_process'
import { cpSync, mkdtempSync, readFileSync, rmSync, symlinkSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'

let copy: string

const textsOf = (root: string) =>
  readFileSync(join(root, 'src/locales/fr/messages.po'), 'utf8')
    .split('\n')
    .filter((line) => line.startsWith('msgid '))

beforeEach(() => {
  copy = mkdtempSync(join(tmpdir(), 'catalogs-'))

  for (const path of ['src', 'lingui.config.js', 'package.json']) cpSync(path, join(copy, path), { recursive: true })
  symlinkSync(resolve('node_modules'), join(copy, 'node_modules'))
})

afterEach(() => {
  rmSync(copy, { recursive: true })
})

describe('the catalogs of texts', () => {
  // `mise web:i18n` collects the texts; the build itself refuses one without its French translation.
  it('hold every text of the code, and no other', () => {
    execFileSync(resolve('node_modules/.bin/lingui'), ['extract', '--clean', '--overwrite'], { cwd: copy, stdio: 'ignore' })

    expect(textsOf('.')).toEqual(textsOf(copy))
  })
})
