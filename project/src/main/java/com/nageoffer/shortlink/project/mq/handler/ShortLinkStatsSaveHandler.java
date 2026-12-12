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

package com.nageoffer.shortlink.project.mq.handler;

import com.nageoffer.shortlink.project.dto.biz.LocaleStatsDTO;
import com.nageoffer.shortlink.project.dto.biz.ShortLinkStatsRecordDTO;
import com.nageoffer.shortlink.project.mq.idempotent.MessageQueueIdempotentHandler;
import com.nageoffer.shortlink.project.service.LocaleStatsService;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.redisson.api.RReadWriteLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import static com.nageoffer.shortlink.project.common.constant.RedisKeyConstant.LOCK_GID_UPDATE_KEY;

/**
 * 短链接访问统计落库处理器，供不同消息中间件的消费者复用
 */
@Component
@RequiredArgsConstructor
public class ShortLinkStatsSaveHandler {

    private final RedissonClient redissonClient;
    private final LocaleStatsService localeStatsService;
    private final ShortLinkStatsPersistenceService persistenceService;
    private final MessageQueueIdempotentHandler idempotentHandler;

    public boolean actualSaveShortLinkStats(ShortLinkStatsRecordDTO statsRecord) {
        String eventKey = statsRecord.getKeys();
        if (idempotentHandler.isAccomplish(eventKey)) {
            return false;
        }
        // 冷缓存可能请求高德，先完成地域解析再持锁并开启数据库事务。
        LocaleStatsDTO locale = localeStatsService.getLocale(statsRecord.getRemoteAddr());
        RReadWriteLock lock = redissonClient.getReadWriteLock(String.format(LOCK_GID_UPDATE_KEY, statsRecord.getFullShortUrl()));
        RLock readLock = lock.readLock();
        boolean inserted;
        readLock.lock();
        try {
            inserted = persistenceService.saveStats(statsRecord, locale);
        } finally {
            readLock.unlock();
        }
        idempotentHandler.setAccomplish(eventKey);
        return inserted;
    }
}
