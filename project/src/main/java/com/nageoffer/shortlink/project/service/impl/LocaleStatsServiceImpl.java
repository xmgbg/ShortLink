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

package com.nageoffer.shortlink.project.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.nageoffer.shortlink.project.dto.biz.LocaleStatsDTO;
import com.nageoffer.shortlink.project.service.LocaleStatsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import static com.nageoffer.shortlink.project.common.constant.RedisKeyConstant.SHORT_LINK_STATS_LOCALE_KEY;
import static com.nageoffer.shortlink.project.common.constant.ShortLinkConstant.AMAP_INFO_CODE_SUCCESS;
import static com.nageoffer.shortlink.project.common.constant.ShortLinkConstant.AMAP_REMOTE_URL;
import static com.nageoffer.shortlink.project.common.constant.ShortLinkConstant.LOCALE_STATS_CACHE_FAIL_VALID_TIME;
import static com.nageoffer.shortlink.project.common.constant.ShortLinkConstant.LOCALE_STATS_CACHE_VALID_TIME;

/**
 * 地域统计接口实现层
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LocaleStatsServiceImpl implements LocaleStatsService {

    /**
     * 缓存中地域信息不存在的占位值
     */
    private static final String LOCALE_STATS_NULL_VALUE = "-";

    /**
     * 缓存中地域信息的字段分隔符
     */
    private static final String LOCALE_STATS_SEPARATOR = "|";

    /**
     * 请求高德接口的超时时间，单位：毫秒
     */
    private static final int AMAP_REQUEST_TIMEOUT = 1000;

    private final StringRedisTemplate stringRedisTemplate;

    @Value("${short-link.stats.locale.amap-key}")
    private String statsLocaleAmapKey;

    @Override
    public LocaleStatsDTO getLocale(String ip) {
        if (StrUtil.isBlank(ip)) {
            return null;
        }
        String localeKey = SHORT_LINK_STATS_LOCALE_KEY + ip;
        String cacheValue = stringRedisTemplate.opsForValue().get(localeKey);
        if (StrUtil.isNotBlank(cacheValue)) {
            // 空值缓存：接口不可用期间不再重复请求，避免持续打满高德配额
            if (Objects.equals(cacheValue, LOCALE_STATS_NULL_VALUE)) {
                return null;
            }
            List<String> localeList = StrUtil.split(cacheValue, LOCALE_STATS_SEPARATOR);
            if (localeList.size() < 3) {
                return null;
            }
            return LocaleStatsDTO.builder()
                    .province(localeList.get(0))
                    .city(localeList.get(1))
                    .adcode(localeList.get(2))
                    .build();
        }
        LocaleStatsDTO localeStatsDTO = requestLocale(ip);
        if (localeStatsDTO == null) {
            stringRedisTemplate.opsForValue().set(
                    localeKey,
                    LOCALE_STATS_NULL_VALUE,
                    LOCALE_STATS_CACHE_FAIL_VALID_TIME,
                    TimeUnit.MILLISECONDS
            );
            return null;
        }
        stringRedisTemplate.opsForValue().set(
                localeKey,
                StrUtil.join(LOCALE_STATS_SEPARATOR, localeStatsDTO.getProvince(), localeStatsDTO.getCity(), localeStatsDTO.getAdcode()),
                LOCALE_STATS_CACHE_VALID_TIME,
                TimeUnit.MILLISECONDS
        );
        return localeStatsDTO;
    }

    /**
     * 请求高德接口解析 IP 所属地域
     *
     * @param ip 访问者 IP
     * @return 地域信息，无法解析时返回 null
     */
    private LocaleStatsDTO requestLocale(String ip) {
        try {
            Map<String, Object> localeParamMap = new HashMap<>();
            localeParamMap.put("key", statsLocaleAmapKey);
            localeParamMap.put("ip", ip);
            // 高德接口默认不设置超时，必须显式限制，否则单次调用可能长时间占用消费线程
            String localeResultStr = HttpUtil.createGet(AMAP_REMOTE_URL)
                    .form(localeParamMap)
                    .timeout(AMAP_REQUEST_TIMEOUT)
                    .execute()
                    .body();
            JSONObject localeResultObj = JSON.parseObject(localeResultStr);
            if (localeResultObj == null) {
                return null;
            }
            String infoCode = localeResultObj.getString("infocode");
            if (!Objects.equals(infoCode, AMAP_INFO_CODE_SUCCESS)) {
                log.warn("获取地域信息失败，IP：{}，高德返回码：{}", ip, infoCode);
                return null;
            }
            String province = localeResultObj.getString("province");
            if (StrUtil.equals(province, "[]")) {
                return null;
            }
            return LocaleStatsDTO.builder()
                    .province(province)
                    .city(localeResultObj.getString("city"))
                    .adcode(localeResultObj.getString("adcode"))
                    .build();
        } catch (Exception ex) {
            log.error("获取地域信息异常，IP：{}", ip, ex);
            return null;
        }
    }
}
