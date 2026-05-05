-- ----------------------------
-- V12: 给扫码签到记录表增加照片URL列
-- 用于移动端「扫码签到」可选拍照：前端先调 /api/sys/file/upload 拿到 URL，
-- 再调 /api/app/attendance/sign 时带上 photoUrl 落库。
-- 与 V10「拍照打卡 attendance_record.photo_url」对称。
--
-- 表名说明（以 entity @TableName 为准）：
--   - com.pengcheng.hr.attendance.entity.SignInRecord -> sign_in_record
-- ----------------------------
ALTER TABLE `sign_in_record`
  ADD COLUMN `photo_url` VARCHAR(512) NULL DEFAULT NULL COMMENT '签到照片URL' AFTER `remark`;
