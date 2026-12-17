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

package com.nageoffer.shortlink.admin.remote.dto.resp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 短链接批量创建失败明细响应对象
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ShortLinkBatchCreateFailRespDTO {

    /**
     * 输入行号，从 1 开始
     */
    private Integer row;

    /**
     * 原始链接
     */
    private String originUrl;

    /**
     * 描述信息
     */
    private String describe;

    /**
     * 失败原因
     */
    private String reason;

    /**
     * 失败类型：PARAM 参数错误、WHITELIST 白名单拦截、DUPLICATE 短码重复、SYSTEM 系统异常
     */
    private String reasonType;
}
