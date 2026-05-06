/**
 * 业务错误码字典 — 与后端 BizErrorCode 镜像
 *
 * 后端文件：
 *   pengcheng-common/src/main/java/com/pengcheng/common/exception/BizErrorCode.java
 *
 * 维护说明：
 *   1. 字段必须与后端枚举一一对应；后端新增枚举值时同步追加
 *   2. 仅前端 toast / 错误展示使用，业务判定优先用 code 数值
 *   3. 401/403 由 request.ts 拦截器特殊处理，不走通用 toast
 */

export enum BizErrorCode {
  /** 200 — 业务成功 */
  SUCCESS = 200,
  /** 400 — 请求参数错误 */
  BAD_REQUEST = 400,
  /** 401 — 未登录或登录已过期 */
  UNAUTHORIZED = 401,
  /** 403 — 没有权限访问 */
  FORBIDDEN = 403,
  /** 404 — 资源不存在（HTTP 层） */
  NOT_FOUND = 404,
  /** 429 — 请求过于频繁（限流） */
  TOO_MANY_REQUESTS = 429,
  /** 500 — 业务处理失败 / 系统繁忙（后端 BUSINESS_ERROR 与 INTERNAL_ERROR 共用） */
  INTERNAL_ERROR = 500,
  /** 502 — 网关错误 */
  BAD_GATEWAY = 502,
  /** 503 — 服务暂不可用 */
  SERVICE_UNAVAILABLE = 503,
  /** 504 — 网关超时 */
  GATEWAY_TIMEOUT = 504
}

/** 默认中文提示文案 */
export const BizErrorMessage: Record<number, string> = {
  [BizErrorCode.SUCCESS]: '操作成功',
  [BizErrorCode.BAD_REQUEST]: '请求参数错误',
  [BizErrorCode.UNAUTHORIZED]: '请先登录',
  [BizErrorCode.FORBIDDEN]: '没有权限访问',
  [BizErrorCode.NOT_FOUND]: '资源不存在',
  [BizErrorCode.TOO_MANY_REQUESTS]: '请求过于频繁，请稍后再试',
  [BizErrorCode.INTERNAL_ERROR]: '系统繁忙，请稍后再试',
  [BizErrorCode.BAD_GATEWAY]: '网关错误',
  [BizErrorCode.SERVICE_UNAVAILABLE]: '服务暂不可用',
  [BizErrorCode.GATEWAY_TIMEOUT]: '网关超时'
}

/** 是否是可重试的错误码（仅 5xx 网关/超时类） */
export function isRetryableErrorCode(code: number | undefined): boolean {
  if (code === undefined || code === null) return false
  return (
    code === BizErrorCode.BAD_GATEWAY ||
    code === BizErrorCode.SERVICE_UNAVAILABLE ||
    code === BizErrorCode.GATEWAY_TIMEOUT
  )
}

/** 是否是可重试的 HTTP 状态码 */
export function isRetryableHttpStatus(status: number | undefined): boolean {
  if (status === undefined || status === null) return false
  // 5xx 服务端错误统一重试，但排除 501 Not Implemented
  return status >= 500 && status < 600 && status !== 501
}

/** 取错误展示文案 */
export function getErrorMessage(code: number | undefined, fallback?: string): string {
  if (code !== undefined && BizErrorMessage[code]) {
    return BizErrorMessage[code]
  }
  return fallback || '请求失败'
}
