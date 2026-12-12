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

package com.nageoffer.shortlink.project.mq.consumer;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.nageoffer.shortlink.project.common.convention.exception.ServiceException;
import com.nageoffer.shortlink.project.dto.biz.ShortLinkStatsRecordDTO;
import com.nageoffer.shortlink.project.mq.StatsMetrics;
import com.nageoffer.shortlink.project.mq.handler.ShortLinkStatsSaveHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.common.message.MessageConst;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 短链接监控状态保存 RocketMQ 消费者
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("'${short-link.mq.type:redis-stream}' == 'rocketmq' or '${short-link.mq.type:redis-stream}' == 'both'")
@RocketMQMessageListener(
        topic = "${short-link.mq.rocketmq.topic:short-link-stats-topic}",
        selectorExpression = "${short-link.mq.rocketmq.tag:stats}",
        consumerGroup = "${short-link.mq.rocketmq.consumer-group:short-link-stats-consumer-group}",
        consumeThreadNumber = 20,
        consumeThreadMax = 20,
        maxReconsumeTimes = 3
)
public class RocketMqStatsConsumer implements RocketMQListener<MessageExt> {

    private final StatsMetrics metrics;
    private final ShortLinkStatsSaveHandler shortLinkStatsSaveHandler;

    @Override
    public void onMessage(MessageExt message) {
        metrics.consume("rocketmq", () -> consume(message));
    }

    private boolean consume(MessageExt message) {
        String messageBody = new String(message.getBody(), StandardCharsets.UTF_8);
        ShortLinkStatsRecordDTO statsRecord = JSON.parseObject(messageBody, ShortLinkStatsRecordDTO.class);
        String messageId = resolveMessageId(statsRecord, message);
        statsRecord.setKeys(messageId);
        return shortLinkStatsSaveHandler.actualSaveShortLinkStats(statsRecord);
    }

    /**
     * 优先使用生产端生成的业务唯一键，缺失时回退到 RocketMQ 唯一键
     * 避免所有缺少业务键的消息共用同一把幂等键，被后续消息误判为重复而丢弃
     *
     * @param statsRecord 短链接访问统计记录
     * @param message     原始消息
     * @return 幂等标识
     */
    private String resolveMessageId(ShortLinkStatsRecordDTO statsRecord, MessageExt message) {
        if (statsRecord == null) {
            throw new ServiceException("统计消息内容为空");
        }
        if (StrUtil.isNotBlank(statsRecord.getKeys())) {
            return statsRecord.getKeys();
        }
        String uniqKey = message.getProperty(MessageConst.PROPERTY_UNIQ_CLIENT_MESSAGE_ID_KEYIDX);
        if (StrUtil.isNotBlank(uniqKey)) {
            log.warn("统计消息缺少业务唯一键，回退使用 RocketMQ 唯一键：{}", uniqKey);
            return "mq:" + uniqKey;
        }
        throw new ServiceException("统计消息缺少唯一标识，无法幂等消费");
    }
}
