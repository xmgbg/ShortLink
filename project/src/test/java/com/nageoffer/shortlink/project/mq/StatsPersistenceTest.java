/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.nageoffer.shortlink.project.mq;

import com.nageoffer.shortlink.project.dao.entity.LinkAccessLogsDO;
import com.nageoffer.shortlink.project.dao.entity.ShortLinkGotoDO;
import com.nageoffer.shortlink.project.dao.mapper.LinkAccessLogsMapper;
import com.nageoffer.shortlink.project.dao.mapper.LinkAccessStatsMapper;
import com.nageoffer.shortlink.project.dao.mapper.ShortLinkGotoMapper;
import com.nageoffer.shortlink.project.dto.biz.ShortLinkStatsRecordDTO;
import com.nageoffer.shortlink.project.mq.handler.ShortLinkStatsPersistenceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StatsPersistenceTest {

    @Mock
    private LinkAccessLogsMapper logs;
    @Mock
    private LinkAccessStatsMapper stats;
    @Mock
    private ShortLinkGotoMapper routes;
    @InjectMocks
    private ShortLinkStatsPersistenceService service;

    private final ShortLinkStatsRecordDTO visit = ShortLinkStatsRecordDTO.builder()
            .keys("event-1").fullShortUrl("example.org/abc").currentDate(new Date(1704067200000L))
            .uvFirstFlag(true).uipFirstFlag(true).build();

    @Test
    void replayAfterCacheExpirySkipsEveryIncrement() {
        when(logs.insert(any())).thenThrow(new DuplicateKeyException("duplicate"));
        when(logs.findUrlByEventKey("event-1")).thenReturn(visit.getFullShortUrl());
        assertFalse(service.saveStats(visit, null));
        verifyNoInteractions(routes, stats);
        verify(logs).insert(argThat((LinkAccessLogsDO row) -> visit.getCurrentDate().equals(row.getCreateTime())
                && visit.getKeys().equals(row.getEventKey())));
    }

    @Test
    void conflictingUrlIsNotAcknowledgedAsDuplicate() {
        when(logs.insert(any())).thenThrow(new DuplicateKeyException("duplicate"));
        when(logs.findUrlByEventKey("event-1")).thenReturn("example.org/other");
        assertThrows(DuplicateKeyException.class, () -> service.saveStats(visit, null));
        verifyNoInteractions(stats);
    }

    @Test
    void laterConstraintFailurePropagatesToTransaction() {
        when(routes.selectOne(any())).thenReturn(ShortLinkGotoDO.builder().gid("group").build());
        doThrow(new DuplicateKeyException("different constraint")).when(stats).shortLinkStats(any());
        assertThrows(DuplicateKeyException.class, () -> service.saveStats(visit, null));
        verify(logs, never()).findUrlByEventKey(any());
    }
}
