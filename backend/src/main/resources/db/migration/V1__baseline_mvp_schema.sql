-- Baseline of the validated MVP schema.
-- All statements are idempotent so databases previously created by Hibernate
-- (ddl-auto=update) can be adopted by Flyway without data loss.

CREATE TABLE IF NOT EXISTS teachers (
    id BIGSERIAL PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    password VARCHAR(255) NOT NULL,
    business_name VARCHAR(255) NOT NULL,
    teaching_category VARCHAR(255) NOT NULL,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_teachers_email ON teachers (email);

CREATE TABLE IF NOT EXISTS branches (
    id BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT NOT NULL REFERENCES teachers (id),
    name VARCHAR(255) NOT NULL,
    address VARCHAR(255),
    contact_number VARCHAR(255),
    email VARCHAR(255),
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);
CREATE INDEX IF NOT EXISTS ix_branches_teacher ON branches (teacher_id);

CREATE TABLE IF NOT EXISTS batches (
    id BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT NOT NULL REFERENCES teachers (id),
    branch_id BIGINT NOT NULL REFERENCES branches (id),
    name VARCHAR(255) NOT NULL,
    subject_or_programme VARCHAR(255),
    schedule_days VARCHAR(255),
    timings VARCHAR(255),
    max_capacity INTEGER,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);
CREATE INDEX IF NOT EXISTS ix_batches_teacher ON batches (teacher_id);
CREATE INDEX IF NOT EXISTS ix_batches_branch ON batches (branch_id);

CREATE TABLE IF NOT EXISTS students (
    id BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT NOT NULL REFERENCES teachers (id),
    branch_id BIGINT NOT NULL REFERENCES branches (id),
    batch_id BIGINT REFERENCES batches (id),
    full_name VARCHAR(255) NOT NULL,
    contact_number VARCHAR(255) NOT NULL,
    parent_or_guardian_name VARCHAR(255),
    age INTEGER,
    date_of_birth DATE,
    joining_date DATE,
    active BOOLEAN,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);
CREATE INDEX IF NOT EXISTS ix_students_teacher_name ON students (teacher_id, full_name);
CREATE INDEX IF NOT EXISTS ix_students_branch ON students (branch_id);
CREATE INDEX IF NOT EXISTS ix_students_batch ON students (batch_id);

CREATE TABLE IF NOT EXISTS attendance (
    id BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT NOT NULL REFERENCES teachers (id),
    branch_id BIGINT NOT NULL REFERENCES branches (id),
    batch_id BIGINT NOT NULL REFERENCES batches (id),
    student_id BIGINT NOT NULL REFERENCES students (id),
    attendance_date DATE NOT NULL,
    status VARCHAR(255) NOT NULL,
    remarks VARCHAR(255),
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_attendance_student_batch_date
    ON attendance (student_id, batch_id, attendance_date);
CREATE INDEX IF NOT EXISTS ix_attendance_teacher_date ON attendance (teacher_id, attendance_date);

CREATE TABLE IF NOT EXISTS fee_records (
    id BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT NOT NULL REFERENCES teachers (id),
    branch_id BIGINT NOT NULL REFERENCES branches (id),
    student_id BIGINT NOT NULL REFERENCES students (id),
    title VARCHAR(255) NOT NULL,
    amount_due NUMERIC(10, 2) NOT NULL,
    amount_paid NUMERIC(10, 2) NOT NULL,
    due_date DATE,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);
CREATE INDEX IF NOT EXISTS ix_fee_records_teacher ON fee_records (teacher_id);
CREATE INDEX IF NOT EXISTS ix_fee_records_student ON fee_records (student_id);

CREATE TABLE IF NOT EXISTS payments (
    id BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT NOT NULL REFERENCES teachers (id),
    branch_id BIGINT NOT NULL REFERENCES branches (id),
    student_id BIGINT NOT NULL REFERENCES students (id),
    fee_record_id BIGINT REFERENCES fee_records (id),
    amount NUMERIC(10, 2) NOT NULL,
    payment_date DATE NOT NULL,
    payment_method VARCHAR(255) NOT NULL,
    notes VARCHAR(255),
    created_at TIMESTAMP(6)
);
CREATE INDEX IF NOT EXISTS ix_payments_teacher ON payments (teacher_id);
CREATE INDEX IF NOT EXISTS ix_payments_student ON payments (student_id);

CREATE TABLE IF NOT EXISTS class_schedules (
    id BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT NOT NULL REFERENCES teachers (id),
    branch_id BIGINT NOT NULL REFERENCES branches (id),
    batch_id BIGINT NOT NULL REFERENCES batches (id),
    day_of_week VARCHAR(255) NOT NULL,
    start_time TIME(6) NOT NULL,
    end_time TIME(6) NOT NULL,
    room_or_location VARCHAR(255),
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);
CREATE INDEX IF NOT EXISTS ix_class_schedules_teacher_day ON class_schedules (teacher_id, day_of_week);
