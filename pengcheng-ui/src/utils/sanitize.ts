/**
 * HTML 净化工具 — 防 XSS
 *
 * 用法：
 *   import { sanitizeHtml } from '@/utils/sanitize'
 *   const safe = sanitizeHtml(rawHtml)
 *   <div v-html="safe"></div>
 *
 * 设计：
 *   - 包装 DOMPurify，统一白名单（与现有富文本/Markdown 渲染兼容）
 *   - 默认禁用脚本 / iframe / form / 事件属性 (onerror, onclick ...)
 *   - 链接强制 rel="noopener noreferrer" 防 reverse tabnabbing
 */

import DOMPurify from 'dompurify'

/** 富文本允许的标签白名单 */
const ALLOWED_TAGS = [
  // 文本结构
  'p', 'br', 'hr', 'div', 'span',
  // 标题
  'h1', 'h2', 'h3', 'h4', 'h5', 'h6',
  // 强调
  'strong', 'b', 'em', 'i', 'u', 's', 'del', 'ins', 'mark', 'small', 'sub', 'sup',
  // 列表
  'ul', 'ol', 'li',
  // 引用与代码
  'blockquote', 'code', 'pre', 'kbd', 'samp',
  // 链接 / 图片
  'a', 'img',
  // 表格
  'table', 'thead', 'tbody', 'tfoot', 'tr', 'td', 'th', 'caption', 'colgroup', 'col'
]

/** 允许的属性白名单 */
const ALLOWED_ATTR = [
  'href', 'target', 'rel',
  'src', 'alt', 'title',
  'class', 'id',
  'colspan', 'rowspan', 'align',
  'width', 'height',
  // data-* 由 DOMPurify 默认放过 data attribute 处理
  'data-id', 'data-type', 'data-lang'
]

/** 一次性钩子：给所有 a 加 rel + target=_blank */
let hookInstalled = false
function installHooks() {
  if (hookInstalled) return
  DOMPurify.addHook('afterSanitizeAttributes', (node) => {
    if (node.nodeName === 'A' && (node as Element).hasAttribute) {
      const el = node as HTMLAnchorElement
      el.setAttribute('rel', 'noopener noreferrer')
      // 默认外链新窗口打开，避免离开当前站点
      if (!el.hasAttribute('target')) {
        el.setAttribute('target', '_blank')
      }
    }
  })
  hookInstalled = true
}

export interface SanitizeOptions {
  /** 是否允许 img 标签（默认允许） */
  allowImages?: boolean
  /** 额外允许的标签 */
  extraTags?: string[]
  /** 额外允许的属性 */
  extraAttrs?: string[]
}

/**
 * 净化 HTML 字符串，去除脚本与不在白名单内的标签/属性。
 *
 * @param input  原始 HTML（可来自后端、Markdown 渲染、用户输入）
 * @param options 可选定制
 * @returns 安全的 HTML 字符串，可直接用于 v-html
 */
export function sanitizeHtml(input: string | null | undefined, options: SanitizeOptions = {}): string {
  if (input === null || input === undefined || input === '') return ''

  installHooks()

  const allowedTags = options.allowImages === false
    ? ALLOWED_TAGS.filter((t) => t !== 'img')
    : ALLOWED_TAGS

  return DOMPurify.sanitize(String(input), {
    ALLOWED_TAGS: [...allowedTags, ...(options.extraTags ?? [])],
    ALLOWED_ATTR: [...ALLOWED_ATTR, ...(options.extraAttrs ?? [])],
    // 禁止以下危险特性
    FORBID_TAGS: ['script', 'iframe', 'object', 'embed', 'form', 'input', 'button', 'style', 'link', 'meta'],
    FORBID_ATTR: ['onerror', 'onload', 'onclick', 'onmouseover', 'onfocus', 'onblur', 'onsubmit', 'onchange', 'style'],
    // 不允许 data: URL（可执行 SVG 脚本），只放 http/https/mailto/tel/相对路径
    ALLOWED_URI_REGEXP: /^(?:(?:https?|mailto|tel|ftp):|[^a-z]|[a-z+.-]+(?:[^a-z+.\-:]|$))/i,
    KEEP_CONTENT: true,
    RETURN_TRUSTED_TYPE: false
  }) as unknown as string
}

/**
 * 仅允许少量内联标签，用于消息气泡 / 搜索高亮等场景。
 */
export function sanitizeInline(input: string | null | undefined): string {
  if (input === null || input === undefined || input === '') return ''
  return DOMPurify.sanitize(String(input), {
    ALLOWED_TAGS: ['br', 'b', 'strong', 'em', 'i', 'mark', 'u', 's', 'span', 'a', 'code'],
    ALLOWED_ATTR: ['class', 'href', 'target', 'rel', 'title']
  }) as unknown as string
}

export default sanitizeHtml
