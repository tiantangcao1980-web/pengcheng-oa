package com.pengcheng.admin.controller.realty;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.pengcheng.common.result.PageResult;
import com.pengcheng.common.result.Result;
import com.pengcheng.realty.commission.dto.CommissionAuditDTO;
import com.pengcheng.realty.commission.dto.CommissionCreateDTO;
import com.pengcheng.realty.commission.dto.CommissionQueryDTO;
import com.pengcheng.realty.commission.dto.CommissionVO;
import com.pengcheng.realty.commission.entity.CommissionApprovalNode;
import com.pengcheng.realty.commission.entity.CommissionChangeLog;
import com.pengcheng.realty.commission.service.CommissionApprovalService;
import com.pengcheng.realty.commission.service.CommissionService;
import com.pengcheng.system.annotation.Log;
import com.pengcheng.system.annotation.Log.BusinessType;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 成交佣金管理控制器
 */
@RestController
@RequestMapping("/admin/commission")
@RequiredArgsConstructor
public class CommissionController {

    private final CommissionService commissionService;
    private final CommissionApprovalService approvalService;

    /**
     * 佣金分页查询
     */
    @GetMapping("/page")
    @SaCheckPermission("realty:commission:list")
    public Result<PageResult<CommissionVO>> page(CommissionQueryDTO query) {
        return Result.ok(commissionService.pageCommissions(query));
    }

    /**
     * 录入佣金
     */
    @PostMapping("/create")
    @SaCheckPermission("realty:commission:add")
    @Log(title = "佣金管理", businessType = BusinessType.INSERT)
    public Result<Long> create(@RequestBody CommissionCreateDTO dto) {
        return Result.ok(commissionService.createCommission(dto));
    }

    /**
     * 财务审核佣金
     */
    @PostMapping("/audit")
    @SaCheckPermission("realty:commission:audit")
    @Log(title = "佣金审核", businessType = BusinessType.UPDATE)
    public Result<Void> audit(@RequestBody CommissionAuditDTO dto) {
        commissionService.auditCommission(dto);
        return Result.ok();
    }

    /**
     * 查询佣金变更日志
     */
    @GetMapping("/changelog")
    public Result<List<CommissionChangeLog>> changeLogs(@RequestParam Long commissionId) {
        return Result.ok(commissionService.getChangeLogs(commissionId));
    }

    /**
     * 检查结佣触发条件
     */
    @GetMapping("/settlement/check")
    public Result<Boolean> checkSettlement(@RequestParam Long dealId) {
        return Result.ok(commissionService.checkSettlementTrigger(dealId));
    }

    // ==================== 4 节点审批流（V51） ====================

    /**
     * 节点审批：业务员→主管→财务→放款。
     *
     * @param id   佣金ID
     * @param node 节点：lead / finance / pay / submit
     * @param body { actorId, actorName, pass(true/false), remark }
     */
    @PostMapping("/{id}/approve/{node}")
    @SaCheckPermission("realty:commission:audit")
    @Log(title = "佣金节点审批", businessType = BusinessType.UPDATE)
    public Result<Void> approveNode(@PathVariable Long id,
                                    @PathVariable String node,
                                    @RequestBody Map<String, Object> body) {
        Long actorId = body.get("actorId") == null ? null : Long.valueOf(body.get("actorId").toString());
        String actorName = body.get("actorName") == null ? null : body.get("actorName").toString();
        boolean pass = body.get("pass") == null || Boolean.parseBoolean(body.get("pass").toString());
        String remark = body.get("remark") == null ? null : body.get("remark").toString();
        switch (node) {
            case "submit" -> approvalService.submit(id, actorId, actorName);
            case "lead" -> approvalService.approveByLead(id, actorId, actorName, pass, remark);
            case "finance" -> approvalService.approveByFinance(id, actorId, actorName, pass, remark);
            case "pay" -> approvalService.markPaid(id, actorId, actorName, remark);
            default -> throw new IllegalArgumentException("未知审批节点：" + node);
        }
        return Result.ok();
    }

    /**
     * 退回到上一节点。
     */
    @PostMapping("/{id}/return-previous")
    @SaCheckPermission("realty:commission:audit")
    @Log(title = "佣金节点退回", businessType = BusinessType.UPDATE)
    public Result<Void> returnPrevious(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Long actorId = body.get("actorId") == null ? null : Long.valueOf(body.get("actorId").toString());
        String actorName = body.get("actorName") == null ? null : body.get("actorName").toString();
        String remark = body.get("remark") == null ? null : body.get("remark").toString();
        approvalService.returnToPrevious(id, actorId, actorName, remark);
        return Result.ok();
    }

    /**
     * 审批链 timeline。
     */
    @GetMapping("/{id}/approval-chain")
    public Result<List<CommissionApprovalNode>> approvalChain(@PathVariable Long id) {
        return Result.ok(approvalService.getApprovalChain(id));
    }
}
