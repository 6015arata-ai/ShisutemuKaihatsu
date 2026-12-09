package com.hackathon.kintai.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UserTest {

    @Test
    void utM11_ライフサイクル補完_空部署とnullフラグ() {
        User user = new User();
        user.setDepartment("  ");
        user.setIsActive(null);
        user.setCreatedAt(null);

        user.onCreate();

        System.out.println("UT-M11 department: " + user.getDepartment()
                + ", isActive: " + user.getIsActive()
                + ", createdAt: " + user.getCreatedAt());
        assertEquals("未設定", user.getDepartment());
        assertTrue(Boolean.TRUE.equals(user.getIsActive()));
        assertNotNull(user.getCreatedAt());
    }
}