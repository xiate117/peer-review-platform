package com.example.peerreview.domain;

public final class DomainEnums {

    private DomainEnums() {
    }

    public enum Role {
        ADMIN, TEACHER, STUDENT
    }

    public enum CourseStatus {
        DRAFT, ACTIVE, CLOSED
    }

    public enum AssignmentStatus {
        DRAFT, PUBLISHED, REVIEWING, GRADING, RELEASED
    }

    public enum SubmissionStatus {
        SUBMITTED, LATE
    }

    public enum ReviewTaskStatus {
        ASSIGNED, DRAFT, COMPLETED, CANCELLED
    }

    public enum GradeStatus {
        DRAFT, PUBLISHED
    }
}
