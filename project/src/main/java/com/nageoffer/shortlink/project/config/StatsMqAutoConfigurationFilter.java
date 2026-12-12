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

package com.nageoffer.shortlink.project.config;

import org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationImportFilter;
import org.springframework.boot.autoconfigure.AutoConfigurationMetadata;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;

import java.util.Arrays;

/**
 * 用同一个开关控制业务 Bean 和 Starter，避免 Redis 模式启动 RocketMQ 客户端。
 */
public class StatsMqAutoConfigurationFilter implements AutoConfigurationImportFilter, EnvironmentAware {

    private boolean rocketMqEnabled;

    @Override
    public void setEnvironment(Environment environment) {
        String mode = environment.getProperty("short-link.mq.type", "redis-stream");
        rocketMqEnabled = switch (mode) {
            case "redis-stream" -> false;
            case "rocketmq", "both" -> true;
            default -> throw new IllegalArgumentException("无效的 short-link.mq.type: " + mode);
        };
    }

    @Override
    public boolean[] match(String[] candidates, AutoConfigurationMetadata metadata) {
        boolean[] matches = new boolean[candidates.length];
        Arrays.fill(matches, true);
        if (!rocketMqEnabled) {
            for (int i = 0; i < candidates.length; i++) {
                if (RocketMQAutoConfiguration.class.getName().equals(candidates[i])) {
                    matches[i] = false;
                }
            }
        }
        return matches;
    }
}
