SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS app_user (
    id BIGINT NOT NULL AUTO_INCREMENT,
    login_name VARCHAR(64) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    role ENUM('ADMIN','TEACHER','STUDENT') NOT NULL,
    active BIT(1) NOT NULL DEFAULT b'1',
    failed_login_attempts INT NOT NULL DEFAULT 0,
    locked_until DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_login (login_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS auth_token (
    id BIGINT NOT NULL AUTO_INCREMENT,
    token VARCHAR(64) NOT NULL,
    user_id BIGINT NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_token_value (token),
    KEY idx_token_user (user_id),
    CONSTRAINT fk_token_user FOREIGN KEY (user_id) REFERENCES app_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS course (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(40) NOT NULL,
    name VARCHAR(120) NOT NULL,
    term VARCHAR(40) NOT NULL,
    teacher_id BIGINT NOT NULL,
    status ENUM('ACTIVE','CLOSED','DRAFT') NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_course_code (code),
    KEY idx_course_teacher (teacher_id),
    CONSTRAINT fk_course_teacher FOREIGN KEY (teacher_id) REFERENCES app_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS course_member (
    id BIGINT NOT NULL AUTO_INCREMENT,
    course_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    group_name VARCHAR(80),
    group_leader BIT(1) NOT NULL DEFAULT b'0',
    active BIT(1) NOT NULL DEFAULT b'1',
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_course_student (course_id, student_id),
    KEY idx_member_student (student_id),
    CONSTRAINT fk_member_course FOREIGN KEY (course_id) REFERENCES course (id),
    CONSTRAINT fk_member_student FOREIGN KEY (student_id) REFERENCES app_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS assignment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    course_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL,
    description LONGTEXT NOT NULL,
    publish_at DATETIME(6) NOT NULL,
    submit_due_at DATETIME(6) NOT NULL,
    review_due_at DATETIME(6) NOT NULL,
    review_count INT NOT NULL,
    teacher_weight INT NOT NULL,
    review_weight INT NOT NULL,
    anonymous BIT(1) NOT NULL DEFAULT b'1',
    rubric_json LONGTEXT NOT NULL,
    status ENUM('DRAFT','GRADING','PUBLISHED','RELEASED','REVIEWING') NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_assignment_course (course_id),
    CONSTRAINT fk_assignment_course FOREIGN KEY (course_id) REFERENCES course (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS submission (
    id BIGINT NOT NULL AUTO_INCREMENT,
    assignment_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    version_no INT NOT NULL,
    content LONGTEXT,
    file_name VARCHAR(255),
    stored_path VARCHAR(500),
    file_size BIGINT,
    current_version BIT(1) NOT NULL DEFAULT b'1',
    status ENUM('LATE','SUBMITTED') NOT NULL,
    submitted_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_submission_version (assignment_id, student_id, version_no),
    KEY idx_submission_student (student_id),
    CONSTRAINT fk_submission_assignment FOREIGN KEY (assignment_id) REFERENCES assignment (id),
    CONSTRAINT fk_submission_student FOREIGN KEY (student_id) REFERENCES app_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS review_task (
    id BIGINT NOT NULL AUTO_INCREMENT,
    assignment_id BIGINT NOT NULL,
    submission_id BIGINT NOT NULL,
    reviewer_id BIGINT NOT NULL,
    status ENUM('ASSIGNED','CANCELLED','COMPLETED','DRAFT') NOT NULL,
    due_at DATETIME(6) NOT NULL,
    assigned_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_once (submission_id, reviewer_id),
    KEY idx_task_assignment (assignment_id),
    KEY idx_task_reviewer (reviewer_id),
    CONSTRAINT fk_task_assignment FOREIGN KEY (assignment_id) REFERENCES assignment (id),
    CONSTRAINT fk_task_submission FOREIGN KEY (submission_id) REFERENCES submission (id),
    CONSTRAINT fk_task_reviewer FOREIGN KEY (reviewer_id) REFERENCES app_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS review_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    task_id BIGINT NOT NULL,
    scores_json LONGTEXT NOT NULL,
    total_score DECIMAL(5,2) NOT NULL,
    review_comment LONGTEXT NOT NULL,
    submitted_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_record_task (task_id),
    CONSTRAINT fk_record_task FOREIGN KEY (task_id) REFERENCES review_task (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS final_grade (
    id BIGINT NOT NULL AUTO_INCREMENT,
    assignment_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    teacher_score DECIMAL(5,2) NOT NULL,
    peer_average DECIMAL(5,2) NOT NULL,
    final_score DECIMAL(5,2) NOT NULL,
    grade_comment LONGTEXT,
    status ENUM('DRAFT','PUBLISHED') NOT NULL,
    version INT NOT NULL DEFAULT 1,
    updated_at DATETIME(6) NOT NULL,
    published_at DATETIME(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_grade_student (assignment_id, student_id),
    KEY idx_grade_student (student_id),
    CONSTRAINT fk_grade_assignment FOREIGN KEY (assignment_id) REFERENCES assignment (id),
    CONSTRAINT fk_grade_student FOREIGN KEY (student_id) REFERENCES app_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ai_grade_suggestion (
    id BIGINT NOT NULL AUTO_INCREMENT,
    assignment_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    submission_id BIGINT NOT NULL,
    generated_by BIGINT NOT NULL,
    provider VARCHAR(40) NOT NULL,
    model_name VARCHAR(80) NOT NULL,
    prompt_version VARCHAR(40) NOT NULL,
    suggested_teacher_score DECIMAL(5,2) NOT NULL,
    confidence_percent INT NOT NULL,
    summary LONGTEXT NOT NULL,
    strengths_json LONGTEXT NOT NULL,
    concerns_json LONGTEXT NOT NULL,
    evidence_json LONGTEXT NOT NULL,
    rubric_json LONGTEXT NOT NULL,
    raw_response LONGTEXT,
    notice VARCHAR(500) NOT NULL,
    accepted_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_ai_grade_assignment_student (assignment_id, student_id, created_at),
    CONSTRAINT fk_ai_grade_assignment FOREIGN KEY (assignment_id) REFERENCES assignment (id),
    CONSTRAINT fk_ai_grade_student FOREIGN KEY (student_id) REFERENCES app_user (id),
    CONSTRAINT fk_ai_grade_submission FOREIGN KEY (submission_id) REFERENCES submission (id),
    CONSTRAINT fk_ai_grade_generated_by FOREIGN KEY (generated_by) REFERENCES app_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS notification (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    type VARCHAR(40) NOT NULL,
    message VARCHAR(500) NOT NULL,
    object_type VARCHAR(40),
    object_id BIGINT,
    is_read BIT(1) NOT NULL DEFAULT b'0',
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_notification_user (user_id, is_read),
    CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES app_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS audit_log (
    id BIGINT NOT NULL AUTO_INCREMENT,
    actor_id BIGINT,
    actor_role VARCHAR(20),
    action VARCHAR(64) NOT NULL,
    object_type VARCHAR(40) NOT NULL,
    object_id BIGINT,
    result VARCHAR(20) NOT NULL,
    ip VARCHAR(64),
    trace_id VARCHAR(64) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_audit_actor (actor_id),
    KEY idx_audit_time (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS business_event (
    id BIGINT NOT NULL AUTO_INCREMENT,
    event_type VARCHAR(64) NOT NULL,
    actor_id BIGINT,
    actor_role VARCHAR(20),
    object_type VARCHAR(40) NOT NULL,
    object_id BIGINT,
    result VARCHAR(20) NOT NULL,
    trace_id VARCHAR(64) NOT NULL,
    properties VARCHAR(2000),
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_event_type_time (event_type, occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
