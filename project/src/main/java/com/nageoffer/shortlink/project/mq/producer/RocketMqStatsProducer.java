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

package com.nageoffer.shortlink.project.mq.producer;

import com.alibaba.fastjson2.JSON;
import com.nageoffer.shortlink.project.dto.biz.ShortLinkStatsRecordDTO;
import com.nageoffer.shortlink.project.mq.ShortLinkStatsProducer;
import com.nageoffer.shortlink.project.mq.StatsMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.apache.rocketmq.spring.support.RocketMQHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

/**
 * 短链接统计 RocketMQ 消息生产者
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("'${short-link.mq.type:redis-stream}' == 'rocketmq' or '${short-link.mq.type:redis-stream}' == 'both'")
public class RocketMqStatsProducer implements ShortLinkStatsProducer {

    private final StatsMetrics metrics;
    private final RocketMQTemplate rocketMQTemplate;

    @Value("${short-link.mq.rocketmq.topic:short-link-stats-topic}")
    private String statsTopic;

    @Value("${short-link.mq.rocketmq.tag:stats}")
    private String statsTag;

    @Override
    public void send(ShortLinkStatsRecordDTO statsRecord) {
        try {
            Message<String> message = MessageBuilder.withPayload(JSON.toJSONString(statsRecord))
                    .setHeader(RocketMQHeaders.KEYS, statsRecord.getKeys())
                    .build();
            // 统计允许丢失、跳转不能失败，因此统一走异步发送并吞掉异常
            rocketMQTemplate.asyncSend(statsTopic + ":" + statsTag, message, new SendCallback() {

                @Override
                public void onSuccess(SendResult sendResult) {
                    boolean success = sendResult.getSendStatus() == SendStatus.SEND_OK;
                    metrics.sent("rocketmq", statsRecord.getKeys(), success);
                    if (!success) {
                        log.warn("统计投递未确认，eventKey={}，status={}", statsRecord.getKeys(), sendResult.getSendStatus());
                    }
                }

                @Override
                public void onException(Throwable throwable) {
                    metrics.sent("rocketmq", statsRecord.getKeys(), false);
                    log.error("统计消息发送失败，消息标识：{}", statsRecord.getKeys(), throwable);
                }
            });
        } catch (Exception ex) {
            metrics.sent("rocketmq", statsRecord.getKeys(), false);
            log.error("统计消息发送异常，消息标识：{}", statsRecord.getKeys(), ex);
        }
    }
}
