package com.example.api.common.logging;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SqlCallTraceListenerTest {

    private final SqlCallTraceListener listener = new SqlCallTraceListener(300, 100);

    @Test
    @DisplayName("insert 는 컬럼 목록, update/select 는 '컬럼 = ?' 로 자리마다 컬럼을 찾는다")
    void placeholderColumns() {
        assertThat(SqlCallTraceListener.placeholderColumns(
                "insert into member (created_at,email,name,password,id) values (?,?,?,?,default)"))
                .containsExactly("created_at", "email", "name", "password", "id");
        assertThat(SqlCallTraceListener.placeholderColumns(
                "update product set stock=?,status=? where id=? and version=?"))
                .containsExactly("stock", "status", "id", "version");
        assertThat(SqlCallTraceListener.placeholderColumns(
                "select m1_0.id from member m1_0 where m1_0.email=?"))
                .containsExactly("email");
    }

    @Test
    @DisplayName("민감한 컬럼과 BCrypt 해시 모양의 값은 가린다")
    void masks() {
        assertThat(listener.maskIfNeeded("password", "anything")).isEqualTo("****");
        assertThat(listener.maskIfNeeded(null, "$2a$10$" + "a".repeat(53))).isEqualTo("****");
        assertThat(listener.maskIfNeeded("email", "a@b.com")).isEqualTo("a@b.com");
    }
}
