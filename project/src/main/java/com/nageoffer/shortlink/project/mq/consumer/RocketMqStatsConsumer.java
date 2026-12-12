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
import com.nageoffer.shortlink.project.mq.handler.ShortLinkStatsSaveHandler;
import com.nageoffer.shortlink.project.mq.idempotent.MessageQueueIdempotentHandler;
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

    private final ShortLinkStatsSaveHandler shortLinkStatsSaveHandler;
    private final MessageQueueIdempotentHandler messageQueueIdempotentHandler;

    @Override
    public void onMessage(MessageExt message) {
        String messageBody = new String(message.getBody(), StandardCharsets.UTF_8);
        ShortLinkStatsRecordDTO statsRecord = JSON.parseObject(messageBody, ShortLinkStatsRecordDTO.class);
        String messageId = resolveMessageId(statsRecord, message);
        statsRecord.setKeys(messageId);
        if (messageQueueIdempotentHandler.isMessageBeingConsumed(messageId)) {
            // 判断当前的这个消息流程是否执行完成
            if (messageQueueIdempotentHandler.isAccomplish(messageId)) {
                return;
            }
            throw new ServiceException("消息未完成流程，需要消息队列重试");
        }
        try {
            shortLinkStatsSaveHandler.actualSaveShortLinkStats(statsRecord);
        } catch (Throwable ex) {
            messageQueueIdempotentHandler.delMessageProcessed(messageId);
            log.error("记录短链接监控消费异常，消息标识：{}", messageId, ex);
            throw ex;
        }
        messageQueueIdempotentHandler.setAccomplish(messageId);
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
        if (statsRecord != null && StrUtil.isNotBlank(statsRecord.getKeys())) {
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
