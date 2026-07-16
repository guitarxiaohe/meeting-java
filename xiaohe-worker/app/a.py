
import time, hmac, hashlib, base64, urllib.parse, json, urllib.request

WEBHOOK = "https://oapi.dingtalk.com/robot/send?access_token=6f080d6f567700747af5192b83ab12ef150e85035aff3ebac9505cd430877535"
SECRET = "SEC9d78a816a9c8915ba48b683c343b3abc7ac95ffb7e7c36139332d9b6d768e8af"

CONTENT = """### 会议纪要

**会议主题**：项目当前版本验收问题复盘与后续流程改进

**关键结论**：
1.  **项目现状**：当前版本原定周三上线，因质量问题推迟至下周一。验收中发现大量明显缺陷（尤其前端），表明版本未达到上线标准。
2.  **问题根源**：
    *   **自测不足**：开发完成后未进行充分自测，导致提交测试后仍有明显bug。
    *   **需求理解模糊**：前期对需求拆解不够细致，开发过程中对需求理解存在偏差。
    *   **代码合并可能存在问题**。
3.  **管理反思**：当前管理较为宽松，缺乏强制性的自测与验收标准，导致版本质量控制不力。

**待办事项**：
*   **责任人：全体开发（前端/后端）、威廉**
    *   **事项**：为保证下周一如期上线，需立即着手解决当前版本的所有剩余问题。可能需要安排周末加班，并需按流程申请。
*   **责任人：威廉**
    *   **事项**：建立并推行更严格的版本管理流程。后续所有节点必须提前1-2天完成，并强制要求开发在提交测试前完成自测。
*   **责任人：各开发成员**
    *   **事项**：从下一个版本开始，必须严格执行前期需求拆解与确认流程。建议花费2-3天时间，将需求拆解至最细粒度，并反复与需求方确认状态流转等细节，再行开发。
*   **责任人：威廉、前端/后端开发**
    *   **事项**：建立更清晰的需求问题处理机制。对于UI细节等模糊地带，应主动与产品/运营沟通确认；对于需求未明确的部分，有权不做或协商后排期。
*   **责任人：威廉**
    *   **事项**：将自测完成度与质量指标纳入开发人员的考核体系，以强制保障版本基础质量。

**风险与补充**：
1.  **当前风险**：版本质量风险高，即使加班，下周一上线仍存在较大压力，可能影响运营。
2.  **流程风险**：若不改进需求拆解、自测和沟通流程，类似问题将在后续版本重复发生。
3.  **补充信息**：
    *   新的、独立的集群测试环境（含新数据库）已基本搭建完成，正在进行数据迁移和验证。后续将与原测试环境并行运行一段时间，验证无问题后将切换至新环境并启用完整的CICD流程。
    *   会议中展示了参观过的“嗨卡”公司案例，其结合ERP/CRM的AI应用及炫酷的数据大屏可供参考。
    *   威廉提到正在规划和推进公司整体的ERP、CRM及大平台方案。
"""

timestamp = str(round(time.time() * 1000))
string_to_sign = f"{timestamp}\n{SECRET}"
sign = urllib.parse.quote_plus(base64.b64encode(
    hmac.new(SECRET.encode(), string_to_sign.encode(), hashlib.sha256).digest()
).decode())

url = f"{WEBHOOK}&timestamp={timestamp}&sign={sign}"

payload = {
    "msgtype": "markdown",
    "markdown": {
        "title": "会议纪要 - 会议65",
        "text": CONTENT
    }
}

req = urllib.request.Request(
    url,
    data=json.dumps(payload).encode("utf-8"),
    headers={"Content-Type": "application/json"}
)

print(urllib.request.urlopen(req).read().decode())
