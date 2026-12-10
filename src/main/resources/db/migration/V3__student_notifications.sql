-- In-app notifications for students (application updates, test results, certificates).
-- Runs automatically through Flyway; if FLYWAY_ENABLED=false, run it by hand once.
create table student_notification (
    id bigint not null auto_increment,
    student_id integer not null,
    title varchar(150) not null,
    message varchar(500) not null,
    link varchar(255),
    created_at datetime(6) not null,
    read_at datetime(6),
    primary key (id)
) engine=InnoDB;

create index idx_notif_student on student_notification (student_id, read_at);
