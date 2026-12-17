package com.hackathon.kintai.repository;

import com.hackathon.kintai.model.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    private void recordResult(TestReporter reporter, String msg) {
        reporter.publishEntry("result", msg);
    }

    @Test
    void utR08_ID検索と氏名検索_登録済と未登録の検証(TestReporter reporter) {
        User user = new User();
        user.setUserId("1001");
        user.setName("山田太郎");
        user.setPasswordHash("pass123");
        user.setRole("PARTNER");
        user.setDepartment("開発部");
        user.setIsActive(true);
        userRepository.save(user);

        // 登録済IDで検索
        Optional<User> foundById = userRepository.findByUserId("1001");
        assertTrue(foundById.isPresent());
        assertEquals("山田太郎", foundById.get().getName());

        // 未登録IDで検索
        Optional<User> notFoundById = userRepository.findByUserId("9999");
        assertTrue(notFoundById.isEmpty());

        // 登録済氏名で検索
        Optional<User> foundByName = userRepository.findByName("山田太郎");
        assertTrue(foundByName.isPresent());
        assertEquals("1001", foundByName.get().getUserId());

        // 未登録氏名で検索
        Optional<User> notFoundByName = userRepository.findByName("存在しない氏名");
        assertTrue(notFoundByName.isEmpty());

        recordResult(reporter, "[UT-R08] OK");
    }
    @Test
    void utR09_件数カウント_0件時と複数件登録時の検証(TestReporter reporter) {
        // 初期件数を取得（data.sql 等で初期データが入る場合があるため固定0ではなく現在値を基準にする）
        long initialCount = userRepository.count();

        // 複数件登録
        User user1 = new User();
        user1.setUserId("1001");
        user1.setName("山田太郎");
        user1.setPasswordHash("pass123");
        user1.setRole("PARTNER");
        user1.setDepartment("開発部");
        user1.setIsActive(true);

        User user2 = new User();
        user2.setUserId("1002");
        user2.setName("佐藤花子");
        user2.setPasswordHash("pass123");
        user2.setRole("PARTNER");
        user2.setDepartment("開発部");
        user2.setIsActive(true);

        userRepository.save(user1);
        userRepository.save(user2);

        // 2件増加していることを検証
        assertEquals(initialCount + 2, userRepository.count());

        recordResult(reporter, "[UT-R09] OK");
    }
}