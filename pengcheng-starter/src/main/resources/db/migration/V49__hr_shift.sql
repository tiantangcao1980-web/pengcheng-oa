-- ===========================================================================
-- V49 — 人事模块批次 2 修复
--   1. hr_employee_profile 增加 dept_id / position_id / salary 字段（支撑异动状态机）
--   2. hr_employee_change 增加 before_salary / after_salary 字段（调薪类型）
--   3. 新增 hr_shift / hr_user_shift / hr_schedule 班次表（替代 9:00/18:00 硬编码）
-- ===========================================================================

-- 1. 员工档案扩展
ALTER TABLE hr_employee_profile
    ADD COLUMN dept_id BIGINT NULL COMMENT '当前部门（异动生效后同步）' AFTER user_id,
    ADD COLUMN position_id BIGINT NULL COMMENT '当前岗位' AFTER dept_id,
    ADD COLUMN salary DECIMAL(12,2) NULL COMMENT '当前薪资（调薪同步）' AFTER position_id;

-- 2. 异动表加 before/after_salary
ALTER TABLE hr_employee_change
    ADD COLUMN before_salary DECIMAL(12,2) NULL COMMENT '调薪前薪资' AFTER after_post_id,
    ADD COLUMN after_salary  DECIMAL(12,2) NULL COMMENT '调薪后薪资' AFTER before_salary;

-- 3. 班次定义表
CREATE TABLE IF NOT EXISTS hr_shift (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL COMMENT '班次名称（如 "标准班 9-18"）',
    code VARCHAR(50) NOT NULL COMMENT '班次编码',
    shift_type TINYINT NOT NULL DEFAULT 1 COMMENT '1-固定 2-弹性 3-排班 4-免打卡',
    work_start TIME NOT NULL COMMENT '上班时间',
    work_end   TIME NOT NULL COMMENT '下班时间',
    cross_day  TINYINT NOT NULL DEFAULT 0 COMMENT '是否跨天',
    late_tolerance_min  INT NOT NULL DEFAULT 0 COMMENT '迟到容忍分钟数',
    early_tolerance_min INT NOT NULL DEFAULT 0 COMMENT '早退容忍分钟数',
    break_minutes  INT NOT NULL DEFAULT 60 COMMENT '午休扣减分钟',
    work_hours DECIMAL(4,2) NULL COMMENT '应工时',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1-启用 0-停用',
    remark VARCHAR(200) NULL,
    create_by BIGINT NULL,
    update_by BIGINT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_shift_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='班次定义';

-- 4. 用户默认班次绑定（多对多 + 时间生效区间）
CREATE TABLE IF NOT EXISTS hr_user_shift (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    shift_id BIGINT NOT NULL,
    effective_start DATE NOT NULL,
    effective_end   DATE NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_user_shift_period (user_id, shift_id, effective_start),
    KEY idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='员工默认班次绑定';

-- 5. 排班记录（弹性 / 排班制岗位）
CREATE TABLE IF NOT EXISTS hr_schedule (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    shift_id BIGINT NOT NULL,
    schedule_date DATE NOT NULL,
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1-生效 0-取消',
    remark VARCHAR(200) NULL,
    create_by BIGINT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_user_date (user_id, schedule_date),
    KEY idx_schedule_date (schedule_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='排班记录';

-- 6. 预置默认班次
INSERT IGNORE INTO hr_shift (name, code, shift_type, work_start, work_end, late_tolerance_min, early_tolerance_min, break_minutes, work_hours, status, remark)
VALUES ('标准班 9-18', 'STANDARD', 1, '09:00:00', '18:00:00', 0, 0, 60, 8.00, 1, '系统默认班次（兼容旧硬编码）');
