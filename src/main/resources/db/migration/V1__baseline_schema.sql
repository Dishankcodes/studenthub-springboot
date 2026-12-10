-- V1: full schema as of December 2026, generated from the JPA entities for MySQL 8.
--
-- Existing databases (created earlier by Hibernate ddl-auto) are NOT changed by
-- this file: Flyway is configured with baseline-on-migrate, so a non-empty
-- database is simply marked as being at version 1 and this script is skipped.
-- It only runs on a brand-new, empty database.
--
-- Future schema changes go in new files: V2__short_description.sql, V3__..., etc.

create table admin (
    admin_id integer not null auto_increment,
    email varchar(255) not null,
    password varchar(255),
    username varchar(255),
    primary key (admin_id)
) engine=InnoDB;

create table admin_audit_log (
    created_at datetime(6) not null,
    id bigint not null auto_increment,
    ip varchar(64),
    action varchar(100) not null,
    details varchar(500),
    admin_email varchar(255),
    path varchar(255),
    primary key (id)
) engine=InnoDB;

create table announcement (
    active bit not null,
    announcement_id integer not null auto_increment,
    course_course_id integer,
    pinned bit not null,
    teacher_teacher_id integer,
    created_at datetime(6),
    message varchar(3000),
    attachment_name varchar(255),
    attachment_url varchar(255),
    title varchar(255),
    audience enum ('ALL','ENROLLED','STUDENTS','TEACHERS'),
    type enum ('COURSE','GENERAL','INTERNSHIP'),
    primary key (announcement_id)
) engine=InnoDB;

create table certificate_template (
    active bit not null,
    created_at date,
    id integer not null auto_increment,
    background_image varchar(255),
    font_color varchar(255),
    font_family varchar(255),
    name varchar(255),
    signature_image varchar(255),
    type enum ('COURSE','INTERNSHIP'),
    primary key (id)
) engine=InnoDB;

create table chat_message (
    chat_room_id integer,
    id integer not null auto_increment,
    seen bit not null,
    sender_id integer,
    timestamp datetime(6),
    content TEXT,
    primary key (id)
) engine=InnoDB;

create table chat_room (
    course_id integer,
    id integer not null auto_increment,
    user1_id integer,
    user2_id integer,
    created_at datetime(6),
    primary key (id)
) engine=InnoDB;

create table chat_user (
    id integer not null auto_increment,
    ref_id integer,
    type enum ('ADMIN','STUDENT','TEACHER'),
    primary key (id)
) engine=InnoDB;

create table connection (
    id integer not null auto_increment,
    receiver_id integer,
    sender_id integer,
    status enum ('ACCEPTED','BLOCK','PENDING'),
    primary key (id)
) engine=InnoDB;

create table course (
    course_id integer not null auto_increment,
    price float(53),
    teacher_id integer not null,
    created_at datetime(6),
    description varchar(255),
    thumbnailurl varchar(255),
    title varchar(255) not null,
    level enum ('ADVANCED','BEGINNER','INTERMEDIATE'),
    status enum ('BLOCKED','DELETED','DRAFT','PUBLISHED') not null,
    type enum ('free','paid') not null,
    primary key (course_id)
) engine=InnoDB;

create table course_certificate (
    course_id integer,
    id integer not null auto_increment,
    issued_at date,
    student_id integer,
    template_id integer,
    certificate_number varchar(255) not null,
    pdf_path varchar(255),
    primary key (id)
) engine=InnoDB;

create table course_module (
    course_id integer not null,
    module_id integer not null auto_increment,
    position integer not null,
    title varchar(255) not null,
    primary key (module_id)
) engine=InnoDB;

create table course_feedback (
    course_course_id integer,
    feedback_id integer not null auto_increment,
    rating integer not null,
    student_studid integer,
    created_at datetime(6),
    comment varchar(1000),
    primary key (feedback_id)
) engine=InnoDB;

create table course_highlight (
    course_id integer not null,
    id integer not null auto_increment,
    position integer,
    text varchar(255),
    primary key (id)
) engine=InnoDB;

create table email_verification_code (
    attempts integer not null,
    expires_at datetime(6) not null,
    id bigint not null auto_increment,
    code_hash varchar(100) not null,
    email varchar(255) not null,
    primary key (id)
) engine=InnoDB;

create table enrollment (
    course_course_id integer not null,
    enrollment_id integer not null auto_increment,
    student_id integer,
    completed_at datetime(6),
    enrolled_at datetime(6),
    status enum ('ACTIVE','BLOCKED','SUSPENDED'),
    primary key (enrollment_id)
) engine=InnoDB;

create table instructor_feedback (
    id integer not null auto_increment,
    rating integer not null,
    student_studid integer not null,
    teacher_teacher_id integer not null,
    created_at datetime(6),
    comment varchar(1000),
    primary key (id)
) engine=InnoDB;

create table internship_application (
    allow_reattempt bit not null,
    badge_given bit not null,
    certificate_generated bit not null,
    certificate_template_id integer,
    id integer not null auto_increment,
    internship_id integer,
    student_studid integer,
    cover_letter varchar(1000),
    badge_title varchar(255),
    email varchar(255),
    full_name varchar(255),
    phone varchar(255),
    resume_url varchar(255),
    status enum ('ACCEPTED','APPLIED','COMPLETED','FAILED','PASSED','REJECTED','SELECTED','TEST_PENDING','TEST_SUBMITTED'),
    primary key (id)
) engine=InnoDB;

create table internship_certificate (
    id integer not null auto_increment,
    internship_id integer,
    issued_at date,
    student_id integer,
    template_id integer,
    certificate_number varchar(255) not null,
    pdf_path varchar(255),
    primary key (id)
) engine=InnoDB;

create table internships (
    admin_admin_id integer,
    course_id integer,
    has_test bit not null,
    id integer not null auto_increment,
    start_date date,
    stipend integer,
    skills varchar(1000),
    description varchar(2000),
    responsibilities varchar(2000),
    duration varchar(255),
    location varchar(255),
    role varchar(255),
    title varchar(255),
    type varchar(255),
    primary key (id)
) engine=InnoDB;

create table internship_test (
    active bit not null,
    duration_minutes integer not null,
    id integer not null auto_increment,
    internship_id integer,
    passing_marks integer not null,
    total_questions_to_show integer not null,
    primary key (id)
) engine=InnoDB;

create table lesson_progress (
    completed bit not null,
    id integer not null auto_increment,
    lesson_lesson_id integer not null,
    student_id integer,
    completed_at datetime(6),
    primary key (id)
) engine=InnoDB;

create table module_lesson (
    free_preview bit not null,
    lesson_id integer not null auto_increment,
    module_id integer not null,
    position integer not null,
    content_url varchar(255),
    title varchar(255) not null,
    type enum ('NOTES','QUIZ','VIDEO'),
    primary key (lesson_id)
) engine=InnoDB;

create table note_category (
    active bit not null,
    category_id integer not null auto_increment,
    name varchar(255) not null,
    primary key (category_id)
) engine=InnoDB;

create table password_reset_code (
    attempts integer not null,
    expires_at datetime(6) not null,
    id bigint not null auto_increment,
    code_hash varchar(100) not null,
    email varchar(255) not null,
    primary key (id)
) engine=InnoDB;

create table quiz (
    lesson_id integer not null,
    quiz_id integer not null auto_increment,
    time_limit integer not null,
    primary key (quiz_id)
) engine=InnoDB;

create table quiz_question (
    course_id integer,
    internship_id integer,
    marks integer not null,
    position integer not null,
    question_id integer not null auto_increment,
    quiz_id integer,
    correct_option varchar(255),
    optiona varchar(255),
    optionb varchar(255),
    optionc varchar(255),
    optiond varchar(255),
    question_text varchar(255),
    question_format enum ('CODE','MCQ','TEXT'),
    type enum ('COURSE','INTERNSHIP'),
    primary key (question_id)
) engine=InnoDB;

create table student (
    email_verified bit,
    joined_on date,
    studid integer not null auto_increment,
    degree varchar(100),
    interests varchar(500),
    college varchar(255),
    email varchar(255) not null,
    fullname varchar(255) not null,
    password varchar(255),
    profile_image varchar(255),
    primary key (studid)
) engine=InnoDB;

create table teacher (
    teacher_id integer not null auto_increment,
    country_code varchar(255),
    email varchar(255) not null,
    firstname varchar(255),
    lastname varchar(255),
    password varchar(255),
    phoneno varchar(255) not null,
    status enum ('ACTIVE','BLOCKED','SUSPENDED') not null,
    primary key (teacher_id)
) engine=InnoDB;

create table teacher_notes (
    approved bit not null,
    category_category_id integer,
    note_id integer not null auto_increment,
    teacher_teacher_id integer,
    approved_at datetime(6),
    uploaded_at datetime(6),
    description varchar(2000),
    file_url varchar(255),
    title varchar(255),
    status enum ('APPROVED','PENDING','REJECTED') not null,
    primary key (note_id)
) engine=InnoDB;

create table teacher_profile (
    experience integer,
    profile_id integer not null auto_increment,
    teacher_id integer not null,
    bio varchar(255),
    profile_image varchar(255),
    qualification varchar(255),
    specialist varchar(255),
    primary key (profile_id)
) engine=InnoDB;

create table test_answer (
    attempt_id integer,
    awarded_marks integer,
    id integer not null auto_increment,
    is_correct bit,
    question_question_id integer,
    answer_text varchar(255),
    selected_option varchar(255),
    primary key (id)
) engine=InnoDB;

create table test_attempt (
    application_id integer,
    id integer not null auto_increment,
    internship_id integer,
    passed bit not null,
    percentage float(53) not null,
    score integer not null,
    student_studid integer,
    submitted bit not null,
    total_marks integer not null,
    primary key (id)
) engine=InnoDB;

alter table admin 
   add constraint UKc0r9atamxvbhjjvy5j8da1kam unique (email);

create index idx_audit_created 
   on admin_audit_log (created_at);

alter table chat_user 
   add constraint uk_chat_user_ref_type unique (ref_id, type);

alter table course 
   add constraint UKlug8xhg6lh7bxw369h4aiatea unique (title, teacher_id);

alter table course_certificate 
   add constraint UKtothrcl8n8fgfosoxcny7p5k1 unique (certificate_number);

create index idx_verify_email 
   on email_verification_code (email);

alter table enrollment 
   add constraint uk_enrollment_student_course unique (student_id, course_course_id);

alter table instructor_feedback 
   add constraint UKjmu7jvs9rtw7b8jr1h1nspl0q unique (teacher_teacher_id, student_studid);

alter table internship_certificate 
   add constraint UK537cetbioojmnu59mksv9c3tv unique (certificate_number);

alter table internship_test 
   add constraint UK6vgx5uh3qvxw16q9sjyg9a7j5 unique (internship_id);

alter table note_category 
   add constraint UKpjfvg971d7sxsv3uadtvo60oy unique (name);

create index idx_reset_email 
   on password_reset_code (email);

alter table quiz 
   add constraint UKhbtoywagqvo25l2h4eswmxsov unique (lesson_id);

alter table student 
   add constraint UKfe0i52si7ybu0wjedj6motiim unique (email);

alter table teacher 
   add constraint UK3kv6k1e64a9gylvkn3gnghc2q unique (email);

alter table teacher 
   add constraint UKki2xej6xls8j5tokj8b0bhw8m unique (phoneno);

alter table teacher_profile 
   add constraint UKjjsd3m4xn059ntiic139e338x unique (teacher_id);

alter table test_attempt 
   add constraint uk_attempt_student_internship unique (student_studid, internship_id);

alter table announcement 
   add constraint FKo9b6rrmyx8bnbaiag6lx7oqc9 
   foreign key (course_course_id) 
   references course (course_id);

alter table announcement 
   add constraint FKfvbnnpj3bfr8co9yb4uhe7wu8 
   foreign key (teacher_teacher_id) 
   references teacher (teacher_id);

alter table chat_message 
   add constraint FKj52yap2xrm9u0721dct0tjor9 
   foreign key (chat_room_id) 
   references chat_room (id);

alter table chat_message 
   add constraint FKj4cy4e59glbqlca7cx7icp4lr 
   foreign key (sender_id) 
   references chat_user (id);

alter table chat_room 
   add constraint FK9onwj5uxkjedfwe97k35mqa7 
   foreign key (course_id) 
   references course (course_id);

alter table chat_room 
   add constraint FKsa65e5iv34detwuwsc1uelwed 
   foreign key (user1_id) 
   references chat_user (id);

alter table chat_room 
   add constraint FKjuv0l1f5mnfh0hy3g2m4gh50k 
   foreign key (user2_id) 
   references chat_user (id);

alter table connection 
   add constraint FKsl4hpdrwgxnqjm2aqtrt1rrwj 
   foreign key (receiver_id) 
   references chat_user (id);

alter table connection 
   add constraint FKgtw6q4hdxiaup9bve541pjdk6 
   foreign key (sender_id) 
   references chat_user (id);

alter table course 
   add constraint FKsybhlxoejr4j3teomm5u2bx1n 
   foreign key (teacher_id) 
   references teacher (teacher_id);

alter table course_certificate 
   add constraint FKe68ywqx992ek782r5oel5gspj 
   foreign key (course_id) 
   references course (course_id);

alter table course_certificate 
   add constraint FKhqoo7wbe6g3lppwsbf1uykrpm 
   foreign key (student_id) 
   references student (studid);

alter table course_certificate 
   add constraint FKiinsuvterdmudrofpdruxtved 
   foreign key (template_id) 
   references certificate_template (id);

alter table course_module 
   add constraint FKkge7sg0xxyo0sxgfelpavhjdj 
   foreign key (course_id) 
   references course (course_id);

alter table course_feedback 
   add constraint FKr3vgse81l4lutcxpkmjaf9h9f 
   foreign key (course_course_id) 
   references course (course_id);

alter table course_feedback 
   add constraint FKj2n12gdp9dyc8qxnw88wh5xm7 
   foreign key (student_studid) 
   references student (studid);

alter table course_highlight 
   add constraint FK9xfs3m4tl9otom0gxd7nd14y6 
   foreign key (course_id) 
   references course (course_id);

alter table enrollment 
   add constraint FKsrohxsncebva8ssubg604hh7c 
   foreign key (course_course_id) 
   references course (course_id);

alter table enrollment 
   add constraint FKio7fsy3vhvfgv7c0gjk15nyk4 
   foreign key (student_id) 
   references student (studid);

alter table instructor_feedback 
   add constraint FKphduaspbf0upbw07vqh21mvc 
   foreign key (student_studid) 
   references student (studid);

alter table instructor_feedback 
   add constraint FKassdl5bpba160l1qhyy37ytvh 
   foreign key (teacher_teacher_id) 
   references teacher (teacher_id);

alter table internship_application 
   add constraint FK6m7pbky3vx3cdxowb325lplbr 
   foreign key (internship_id) 
   references internships (id);

alter table internship_application 
   add constraint FKbo3qmeu0rp251a5gir16kf8g3 
   foreign key (student_studid) 
   references student (studid);

alter table internship_certificate 
   add constraint FKlfoclw3ai0hwsa53uw4hyxin4 
   foreign key (internship_id) 
   references internships (id);

alter table internship_certificate 
   add constraint FKfco0qoroql1sb4e5udq3w5v4e 
   foreign key (student_id) 
   references student (studid);

alter table internship_certificate 
   add constraint FKlggcrojo6t0bpk5inr8eg864o 
   foreign key (template_id) 
   references certificate_template (id);

alter table internships 
   add constraint FK1bob1bk0oqoh9wgo0bi4pgb2w 
   foreign key (admin_admin_id) 
   references admin (admin_id);

alter table internships 
   add constraint FK3n8s2ay43gj92nchdtq1kdlhl 
   foreign key (course_id) 
   references course (course_id);

alter table internship_test 
   add constraint FK873ay6nk086rt6srfj11qdbc0 
   foreign key (internship_id) 
   references internships (id);

alter table lesson_progress 
   add constraint FKhe54piy1e6e280qa0fuhkaeya 
   foreign key (lesson_lesson_id) 
   references module_lesson (lesson_id);

alter table lesson_progress 
   add constraint FKmrtq8o2chrc95yjsbxmt338wy 
   foreign key (student_id) 
   references student (studid);

alter table module_lesson 
   add constraint FKjl2o1uorbf8rwj7bfkunwax54 
   foreign key (module_id) 
   references course_module (module_id);

alter table quiz 
   add constraint FKhwu80tfux5i7my0pi36viuach 
   foreign key (lesson_id) 
   references module_lesson (lesson_id);

alter table quiz_question 
   add constraint FKhe3x3u352od9u653jpn2seda1 
   foreign key (course_id) 
   references course (course_id);

alter table quiz_question 
   add constraint FKrqa9vkop1bdhuy8muqtvyiq0j 
   foreign key (internship_id) 
   references internships (id);

alter table quiz_question 
   add constraint FKdtynvfjgh6e7fd8l0wk37nrpc 
   foreign key (quiz_id) 
   references quiz (quiz_id);

alter table teacher_notes 
   add constraint FK2seb67pbbu381vdp8gjo5cfwh 
   foreign key (category_category_id) 
   references note_category (category_id);

alter table teacher_notes 
   add constraint FK44w1v0sdh9onvhnjysvqyoow2 
   foreign key (teacher_teacher_id) 
   references teacher (teacher_id);

alter table teacher_profile 
   add constraint FKiiq1yfn9w3w0u6ks12s3xygbd 
   foreign key (teacher_id) 
   references teacher (teacher_id);

alter table test_answer 
   add constraint FKkh50gt11a6v2huvyuy75x997y 
   foreign key (attempt_id) 
   references test_attempt (id);

alter table test_answer 
   add constraint FKtqgpwhskvcp4gavfk0wj5g0bg 
   foreign key (question_question_id) 
   references quiz_question (question_id);

alter table test_attempt 
   add constraint FKdgyp7o5h1iogrlgjlwlp8hr0y 
   foreign key (internship_id) 
   references internships (id);

alter table test_attempt 
   add constraint FKmsa4r5lt3i73ajrrtwsrsdy84 
   foreign key (student_studid) 
   references student (studid);
