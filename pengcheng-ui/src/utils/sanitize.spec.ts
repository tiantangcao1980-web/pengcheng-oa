/**
 * 单测：sanitizeHtml / sanitizeInline
 *
 * 运行：npm run test
 */

import { describe, it, expect } from 'vitest'
import { sanitizeHtml, sanitizeInline } from './sanitize'

describe('sanitizeHtml', () => {
  it('strips <script> tags', () => {
    const dirty = '<p>hi</p><script>alert(1)</script>'
    const clean = sanitizeHtml(dirty)
    expect(clean).toContain('<p>hi</p>')
    expect(clean.toLowerCase()).not.toContain('<script')
    expect(clean.toLowerCase()).not.toContain('alert(1)')
  })

  it('strips img onerror handler', () => {
    const dirty = '<img src="x" onerror="alert(1)" />'
    const clean = sanitizeHtml(dirty)
    expect(clean).not.toMatch(/onerror/i)
  })

  it('strips inline event handlers on regular tags', () => {
    const dirty = '<a href="https://example.com" onclick="steal()">click</a>'
    const clean = sanitizeHtml(dirty)
    expect(clean).not.toMatch(/onclick/i)
    expect(clean).toContain('href="https://example.com"')
  })

  it('forces rel=noopener on anchors', () => {
    const dirty = '<a href="https://evil.example">x</a>'
    const clean = sanitizeHtml(dirty)
    expect(clean).toMatch(/rel="noopener noreferrer"/)
  })

  it('preserves common markdown-rendered tags', () => {
    const dirty = '<h1>title</h1><p><strong>bold</strong> and <em>em</em></p><ul><li>a</li></ul><pre><code>x</code></pre>'
    const clean = sanitizeHtml(dirty)
    expect(clean).toContain('<h1>title</h1>')
    expect(clean).toContain('<strong>bold</strong>')
    expect(clean).toContain('<em>em</em>')
    expect(clean).toContain('<li>a</li>')
    expect(clean).toContain('<code>x</code>')
  })

  it('preserves table tags', () => {
    const dirty = '<table><tr><td>a</td><td>b</td></tr></table>'
    const clean = sanitizeHtml(dirty)
    expect(clean).toContain('<table>')
    expect(clean).toContain('<td>a</td>')
  })

  it('strips iframe', () => {
    const dirty = '<iframe src="https://evil"></iframe><p>ok</p>'
    const clean = sanitizeHtml(dirty)
    expect(clean.toLowerCase()).not.toContain('<iframe')
    expect(clean).toContain('<p>ok</p>')
  })

  it('strips inline style attribute', () => {
    const dirty = '<p style="background:url(javascript:alert(1))">x</p>'
    const clean = sanitizeHtml(dirty)
    expect(clean).not.toMatch(/style=/i)
    expect(clean).not.toMatch(/javascript:/i)
  })

  it('returns empty string for null/undefined/empty', () => {
    expect(sanitizeHtml('')).toBe('')
    expect(sanitizeHtml(null)).toBe('')
    expect(sanitizeHtml(undefined)).toBe('')
  })

  it('blocks javascript: URL on anchor', () => {
    const dirty = '<a href="javascript:alert(1)">x</a>'
    const clean = sanitizeHtml(dirty)
    expect(clean).not.toMatch(/javascript:/i)
  })

  it('drops images when allowImages=false', () => {
    const dirty = '<p>hi</p><img src="x.png">'
    const clean = sanitizeHtml(dirty, { allowImages: false })
    expect(clean.toLowerCase()).not.toContain('<img')
  })
})

describe('sanitizeInline', () => {
  it('keeps <mark> for highlight', () => {
    const dirty = 'hello <mark>world</mark>'
    const clean = sanitizeInline(dirty)
    expect(clean).toContain('<mark>world</mark>')
  })

  it('strips <script> in inline context', () => {
    const dirty = '<script>alert(1)</script>plain'
    const clean = sanitizeInline(dirty)
    expect(clean.toLowerCase()).not.toContain('<script')
    expect(clean).toContain('plain')
  })

  it('strips block tags from inline-only mode', () => {
    const dirty = '<div><h1>x</h1></div>'
    const clean = sanitizeInline(dirty)
    // h1/div 不在内联白名单，应被剥
    expect(clean.toLowerCase()).not.toContain('<h1')
    expect(clean.toLowerCase()).not.toContain('<div')
    expect(clean).toContain('x')
  })

  it('handles null/empty', () => {
    expect(sanitizeInline('')).toBe('')
    expect(sanitizeInline(null)).toBe('')
    expect(sanitizeInline(undefined)).toBe('')
  })
})
