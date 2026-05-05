-- ----------------------------
-- V10: 给考勤打卡记录表增加照片URL列
-- 用于移动端「拍照打卡」：前端先调 /api/sys/file/upload 拿到 URL，
-- 再调 /api/app/attendance/clock 时带上 photoUrl 落库。
-- ----------------------------
ALTER TABLE `attendance_record`
  ADD COLUMN `photo_url` VARCHAR(512) NULL DEFAULT NULL COMMENT '打卡照片URL' AFTER `clock_out_status`;
