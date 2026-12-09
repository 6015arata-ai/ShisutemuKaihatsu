package com.hackathon.kintai.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ShiftRequestTest {

    @Test
    void utM12_初期値設定_statusがREQUESTになること() {
        ShiftRequest shiftRequest = new ShiftRequest();

        System.out.println("UT-M12 status: " + shiftRequest.getStatus());
        assertEquals("REQUEST", shiftRequest.getStatus());
    }
}