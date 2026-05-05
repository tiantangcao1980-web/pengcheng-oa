/**
 * 拍照打卡 / 签到的"孤儿照片"统一清理工具。
 *
 * 业务背景：
 *   - 用户拍照后会先调 /api/sys/file/upload 拿到 photoUrl，
 *     再随业务接口（打卡/签到）一起提交。
 *   - 如果用户在拿到 photoUrl 之后中途取消、重拍、退出页面，
 *     这张已上传的图片就成了"孤儿"——后端 OSS/COS 上有，但没人引用。
 *   - 业务接口失败也属同种情况，需要在下次重试 / 退出时清理。
 *
 * 使用方式：
 *   const orphan = createOrphanPhotoTracker()
 *   // 上传成功后：
 *   orphan.set(photoUrl)
 *   // 提交业务接口成功后：
 *   orphan.consume()
 *   // 重拍 / onUnload 时：
 *   await orphan.clear()
 *
 *   // 提取上传响应里的 url（兼容 res.data 是字符串或 { url } 对象）
 *   const photoUrl = extractUploadedUrl(uploadRes)
 */
import { deleteUploadedFile } from './api.js'

/** 兼容 res.data 直接是 URL 字符串、或是 { url } 对象的两种返回结构 */
export function extractUploadedUrl(uploadRes) {
  if (!uploadRes) return ''
  return uploadRes.data?.url || uploadRes.data || ''
}

/**
 * 创建一个独立的孤儿照片追踪器（每个使用方维护各自的 url）。
 * 使用闭包避免页面间状态串扰。
 */
export function createOrphanPhotoTracker() {
  let pendingUrl = ''

  /** 标记一次刚上传成功、尚未随业务接口落库的 photoUrl */
  function set(url) {
    if (url) pendingUrl = url
  }

  /** 业务接口成功后调用：标记 photoUrl 已被业务引用，不再是孤儿 */
  function consume() {
    pendingUrl = ''
  }

  /**
   * 清理已上传但未提交的孤儿照片（重拍 / 退出页面前调用）。
   * - 失败不阻塞主流程（catch 后忽略）
   * - 提前置空 pendingUrl，避免并发场景下重复触发删除
   */
  async function clear() {
    if (!pendingUrl) return
    const orphanUrl = pendingUrl
    pendingUrl = ''
    try {
      await deleteUploadedFile(orphanUrl)
    } catch (err) {
      console.warn('[photo-orphan] 清理孤儿照片失败:', err && err.message)
    }
  }

  return { set, consume, clear }
}
