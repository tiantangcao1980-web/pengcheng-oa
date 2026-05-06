// -*- coding: utf-8 -*-
/**
 * v-permission 按钮级权限指令
 *
 * 用法：
 *   <n-button v-permission="'system:user:edit'">编辑</n-button>
 *   <n-button v-permission="['system:user:edit', 'system:user:delete']">编辑或删除</n-button>
 *
 * 行为：
 *   - 当 user store 中 permissions 不包含传入权限码时，将元素 display 设为 none，
 *     而非直接 remove，以便切换登录用户后无需重新挂载也能恢复。
 *   - admin 角色拥有全部权限（沿用 user store hasPermission 的语义）。
 *   - 传入数组时为「OR」语义，命中任何一个即显示。
 */
import type { App, Directive, DirectiveBinding } from 'vue'
import { useUserStore } from '@/stores/user'

type PermValue = string | string[] | undefined | null

function checkPermission(value: PermValue): boolean {
  if (!value) return true
  const userStore = useUserStore()
  // admin 走 hasPermission 内部判断
  if (Array.isArray(value)) {
    return value.length === 0 || value.some(code => userStore.hasPermission(code))
  }
  return userStore.hasPermission(value)
}

function applyVisibility(el: HTMLElement, visible: boolean) {
  if (visible) {
    // 还原原始 display 值
    const original = el.dataset.permOriginalDisplay
    if (original !== undefined) {
      el.style.display = original
    } else {
      el.style.removeProperty('display')
    }
  } else {
    if (el.dataset.permOriginalDisplay === undefined) {
      el.dataset.permOriginalDisplay = el.style.display || ''
    }
    el.style.display = 'none'
  }
}

export const permission: Directive<HTMLElement, PermValue> = {
  mounted(el: HTMLElement, binding: DirectiveBinding<PermValue>) {
    applyVisibility(el, checkPermission(binding.value))
  },
  updated(el: HTMLElement, binding: DirectiveBinding<PermValue>) {
    if (binding.value === binding.oldValue) return
    applyVisibility(el, checkPermission(binding.value))
  }
}

export function setupPermissionDirective(app: App): void {
  app.directive('permission', permission)
}

export default permission
