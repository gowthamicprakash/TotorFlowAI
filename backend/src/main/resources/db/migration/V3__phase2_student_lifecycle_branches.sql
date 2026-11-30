-- Phase 2: student lifecycle, multiple branches and branch transfer history.

-- Branches -----------------------------------------------------------------
ALTER TABLE branches ADD COLUMN IF NOT EXISTS branch_code VARCHAR(32);
ALTER TABLE branches ADD COLUMN IF NOT EXISTS city VARCHAR(128);
ALTER TABLE branches ADD COLUMN IF NOT EXISTS state VARCHAR(128);
ALTER TABLE branches ADD COLUMN IF NOT EXISTS postal_code VARCHAR(32);
ALTER TABLE branches ADD COLUMN IF NOT EXISTS status VARCHAR(16);

-- Backfill existing rows created before Phase 2.
UPDATE branches SET branch_code = 'MAIN-' || id WHERE branch_code IS NULL;
UPDATE branches SET status = 'ACTIVE' WHERE status IS NULL;

ALTER TABLE branches ALTER COLUMN branch_code SET NOT NULL;
ALTER TABLE branches ALTER COLUMN status SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS ux_branches_teacher_code ON branches (teacher_id, branch_code);
CREATE INDEX IF NOT EXISTS ix_branches_teacher_status ON branches (teacher_id, status);

-- Students -----------------------------------------------------------------
ALTER TABLE students ADD COLUMN IF NOT EXISTS email VARCHAR(255);
ALTER TABLE students ADD COLUMN IF NOT EXISTS gender VARCHAR(32);
ALTER TABLE students ADD COLUMN IF NOT EXISTS address VARCHAR(500);
ALTER TABLE students ADD COLUMN IF NOT EXISTS status VARCHAR(16);
ALTER TABLE students ADD COLUMN IF NOT EXISTS withdrawn_at TIMESTAMP(6);
ALTER TABLE students ADD COLUMN IF NOT EXISTS withdrawal_reason VARCHAR(500);

UPDATE students
SET status = CASE WHEN active IS FALSE THEN 'WITHDRAWN' ELSE 'ACTIVE' END
WHERE status IS NULL;

UPDATE students
SET withdrawn_at = COALESCE(updated_at, created_at)
WHERE status = 'WITHDRAWN' AND withdrawn_at IS NULL;

ALTER TABLE students ALTER COLUMN status SET NOT NULL;

CREATE INDEX IF NOT EXISTS ix_students_teacher_status ON students (teacher_id, status);
CREATE INDEX IF NOT EXISTS ix_students_branch_status ON students (branch_id, status);
CREATE INDEX IF NOT EXISTS ix_students_teacher_contact ON students (teacher_id, contact_number);

-- Student branch transfer history -----------------------------------------
CREATE TABLE IF NOT EXISTS student_branch_history (
    id BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT NOT NULL REFERENCES teachers (id),
    student_id BIGINT NOT NULL REFERENCES students (id),
    previous_branch_id BIGINT REFERENCES branches (id),
    new_branch_id BIGINT NOT NULL REFERENCES branches (id),
    transfer_date TIMESTAMP(6) NOT NULL,
    reason VARCHAR(500),
    performed_by VARCHAR(255),
    created_at TIMESTAMP(6)
);

CREATE INDEX IF NOT EXISTS ix_student_branch_history_student
    ON student_branch_history (student_id, transfer_date);
CREATE INDEX IF NOT EXISTS ix_student_branch_history_teacher
    ON student_branch_history (teacher_id, transfer_date);
