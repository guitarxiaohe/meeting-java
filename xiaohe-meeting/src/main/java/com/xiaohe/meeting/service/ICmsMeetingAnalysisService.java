package com.xiaohe.meeting.service;

import com.xiaohe.meeting.domain.analysis.CmsMeetingAnalysisOverview;
import com.xiaohe.meeting.domain.analysis.CmsMeetingAnalysisQuery;

/**
 * 会议分析业务接口。
 */
public interface ICmsMeetingAnalysisService
{
    /** 查询会议分析总览 */
    CmsMeetingAnalysisOverview selectOverview(CmsMeetingAnalysisQuery query);
}
