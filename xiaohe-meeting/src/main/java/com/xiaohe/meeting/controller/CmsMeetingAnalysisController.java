package com.xiaohe.meeting.controller;

import com.xiaohe.meeting.domain.analysis.CmsMeetingAnalysisQuery;
import com.xiaohe.meeting.service.ICmsMeetingAnalysisService;
import com.xiaohe.common.core.controller.BaseController;
import com.xiaohe.common.core.domain.AjaxResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 会议分析 Controller。
 */
@RestController
@RequestMapping("/cms/meeting/analysis")
public class CmsMeetingAnalysisController extends BaseController
{
    @Autowired
    private ICmsMeetingAnalysisService meetingAnalysisService;

    /** 查询会议分析总览 */
    @PreAuthorize("@ss.hasPermi('cms:meeting:list')")
    @GetMapping("/overview")
    public AjaxResult overview(CmsMeetingAnalysisQuery query)
    {
        return AjaxResult.success(meetingAnalysisService.selectOverview(query));
    }
}
