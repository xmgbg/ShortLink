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

package com.nageoffer.shortlink.admin.controller;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.nageoffer.shortlink.admin.common.convention.result.Result;
import com.nageoffer.shortlink.admin.common.convention.result.Results;
import com.nageoffer.shortlink.admin.remote.ShortLinkActualRemoteService;
import com.nageoffer.shortlink.admin.remote.dto.req.ShortLinkBatchCreateReqDTO;
import com.nageoffer.shortlink.admin.remote.dto.req.ShortLinkCreateReqDTO;
import com.nageoffer.shortlink.admin.remote.dto.req.ShortLinkPageReqDTO;
import com.nageoffer.shortlink.admin.remote.dto.req.ShortLinkUpdateReqDTO;
import com.nageoffer.shortlink.admin.remote.dto.resp.ShortLinkBaseInfoRespDTO;
import com.nageoffer.shortlink.admin.remote.dto.resp.ShortLinkBatchCreateFailExcelVO;
import com.nageoffer.shortlink.admin.remote.dto.resp.ShortLinkBatchCreateFailRespDTO;
import com.nageoffer.shortlink.admin.remote.dto.resp.ShortLinkBatchCreateRespDTO;
import com.nageoffer.shortlink.admin.remote.dto.resp.ShortLinkCreateRespDTO;
import com.nageoffer.shortlink.admin.remote.dto.resp.ShortLinkPageRespDTO;
import com.nageoffer.shortlink.admin.toolkit.EasyExcelWebUtil;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * 短链接后管控制层
 */
@RestController(value = "shortLinkControllerByAdmin")
@RequiredArgsConstructor
public class ShortLinkController {

    private final ShortLinkActualRemoteService shortLinkActualRemoteService;

    /**
     * 创建短链接
     */
    @PostMapping("/api/short-link/admin/v1/create")
    public Result<ShortLinkCreateRespDTO> createShortLink(@RequestBody ShortLinkCreateReqDTO requestParam) {
        return shortLinkActualRemoteService.createShortLink(requestParam);
    }

    /**
     * 批量创建短链接
     */
    @SneakyThrows
    @PostMapping("/api/short-link/admin/v1/create/batch")
    public void batchCreateShortLink(@RequestBody ShortLinkBatchCreateReqDTO requestParam, HttpServletResponse response) {
        Result<ShortLinkBatchCreateRespDTO> shortLinkBatchCreateRespDTOResult = shortLinkActualRemoteService.batchCreateShortLink(requestParam);
        if (!shortLinkBatchCreateRespDTOResult.isSuccess()) {
            // 整批失败时返回 JSON 错误体，避免写出一个空 Excel
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(JSON.toJSONString(shortLinkBatchCreateRespDTOResult));
            return;
        }
        ShortLinkBatchCreateRespDTO batchResult = shortLinkBatchCreateRespDTOResult.getData();
        List<ShortLinkBaseInfoRespDTO> baseLinkInfos = batchResult.getBaseLinkInfos() == null
                ? new ArrayList<>() : batchResult.getBaseLinkInfos();
        List<ShortLinkBatchCreateFailRespDTO> failList = batchResult.getFailList() == null
                ? new ArrayList<>() : batchResult.getFailList();
        List<ShortLinkBatchCreateFailExcelVO> failExcelList = failList.stream()
                .map(each -> ShortLinkBatchCreateFailExcelVO.builder()
                        .row(each.getRow())
                        .originUrl(each.getOriginUrl())
                        .describe(each.getDescribe())
                        .failType(failTypeLabel(each.getReasonType()))
                        .reason(each.getReason())
                        .build())
                .toList();
        response.setHeader("X-Batch-Success-Count", String.valueOf(baseLinkInfos.size()));
        response.setHeader("X-Batch-Fail-Count", String.valueOf(failList.size()));
        String fileName = "批量创建短链接-成功" + baseLinkInfos.size() + "-失败" + failList.size();
        EasyExcelWebUtil.writeBatchResult(response, fileName,
                ShortLinkBaseInfoRespDTO.class, baseLinkInfos,
                ShortLinkBatchCreateFailExcelVO.class, failExcelList);
    }

    /**
     * 失败类型枚举值转中文，导出时给用户看
     *
     * @param reasonType 失败类型
     * @return 中文标签
     */
    private String failTypeLabel(String reasonType) {
        if (reasonType == null) {
            return "系统异常";
        }
        return switch (reasonType) {
            case "PARAM" -> "参数错误";
            case "WHITELIST" -> "域名白名单拦截";
            case "DUPLICATE" -> "短码重复";
            default -> "系统异常";
        };
    }

    /**
     * 修改短链接
     */
    @PostMapping("/api/short-link/admin/v1/update")
    public Result<Void> updateShortLink(@RequestBody ShortLinkUpdateReqDTO requestParam) {
        shortLinkActualRemoteService.updateShortLink(requestParam);
        return Results.success();
    }

    /**
     * 分页查询短链接
     */
    @GetMapping("/api/short-link/admin/v1/page")
    public Result<Page<ShortLinkPageRespDTO>> pageShortLink(ShortLinkPageReqDTO requestParam) {
        return shortLinkActualRemoteService.pageShortLink(requestParam.getGid(), requestParam.getOrderTag(), requestParam.getCurrent(), requestParam.getSize());
    }
}
