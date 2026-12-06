create table cerberus.monthly_message_statistics (
    chat_id bigint not null,
    month_start date not null,
    user_id bigint not null,
    message_count bigint not null check (message_count > 0),
    primary key (chat_id, month_start, user_id),
    check (extract(day from month_start) = 1)
);
