<template>
	<view class="page">
		<scroll-view scroll-y class="content">
			<!-- 基本信息 -->
			<view class="card">
				<view class="card-title">佣金信息</view>
				<view class="info-row">
					<text class="info-label">项目</text>
					<text class="info-value">{{ detail.projectName || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">客户</text>
					<text class="info-value">{{ detail.customerName || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">房号</text>
					<text class="info-value">{{ detail.roomNo || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">应结金额</text>
					<text class="info-value amount">¥ {{ detail.commissionAmount || '0.00' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">期次</text>
					<text class="info-value">{{ detail.period || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">状态</text>
					<view class="status-tag" :class="getStatusClass(detail.status)">
						<text>{{ getStatusText(detail.status) }}</text>
					</view>
				</view>
			</view>

			<!-- 审批节点 -->
			<view class="card">
				<view class="card-title">审批流程</view>
				<view class="approval-empty" v-if="!approvalNodes.length">
					<text>暂无审批节点</text>
				</view>
				<view class="approval-flow" v-else>
					<view class="flow-item" v-for="(node, idx) in approvalNodes" :key="idx">
						<view class="flow-dot" :class="{ active: node.status === 1, pending: node.status === 0, rejected: node.status === 9 }"></view>
						<view class="flow-line" v-if="idx < approvalNodes.length - 1"
							:class="{ active: node.status === 1 }"></view>
						<view class="flow-info">
							<text class="flow-name">{{ node.name }}</text>
							<text class="flow-desc">{{ node.handler || '待指派' }} · {{ node.time || '--' }}</text>
							<text class="flow-comment" v-if="node.comment">{{ node.comment }}</text>
						</view>
					</view>
				</view>
			</view>

			<!-- 变更日志 -->
			<view class="card">
				<view class="card-title">变更日志</view>
				<view class="empty-tip" v-if="!changelog.length">
					<text>暂无日志</text>
				</view>
				<view class="log-item" v-for="(log, i) in changelog" :key="i">
					<text class="log-action">{{ log.action || log.changeType || '变更' }}</text>
					<text class="log-time">{{ log.createTime || log.time || '--' }}</text>
					<text class="log-detail" v-if="log.remark">{{ log.remark }}</text>
				</view>
			</view>
		</scroll-view>

		<!-- 底部操作 -->
		<view class="bottom-bar" v-if="canAudit">
			<button class="btn-reject" @tap="openAuditDialog(9)">驳回</button>
			<button class="btn-approve" @tap="openAuditDialog(1)">通过</button>
		</view>

		<!-- 审核弹窗 -->
		<u-popup :show="showAudit" mode="center" round="16" @close="showAudit = false">
			<view class="audit-popup">
				<view class="audit-title">{{ auditAction === 1 ? '审核通过' : '审核驳回' }}</view>
				<textarea class="audit-input" v-model="auditRemark" placeholder="请输入审核意见（必填）" />
				<view class="audit-btns">
					<button class="audit-cancel" @tap="showAudit = false">取消</button>
					<button class="audit-confirm" @tap="submitAudit">确认</button>
				</view>
			</view>
		</u-popup>
	</view>
</template>

<script>
	import { auditCommission, getCommissionChangelog, getCommissionPage } from '../../utils/api.js'

	export default {
		data() {
			return {
				commissionId: '',
				detail: {},
				approvalNodes: [],
				changelog: [],
				showAudit: false,
				auditAction: 1,
				auditRemark: ''
			}
		},
		computed: {
			canAudit() {
				return this.detail && this.detail.status === 0
			}
		},
		onLoad(opts) {
			this.commissionId = opts.id
		},
		onShow() {
			if (this.commissionId) {
				this.loadDetail()
				this.loadChangelog()
			}
		},
		methods: {
			getStatusText(status) {
				const map = { 0: '待审核', 1: '已审核', 2: '已结算', 9: '已驳回' }
				return map[status] || '--'
			},
			getStatusClass(status) {
				const map = { 0: 'status-pending', 1: 'status-audited', 2: 'status-settled', 9: 'status-rejected' }
				return map[status] || 'status-pending'
			},
			async loadDetail() {
				try {
					// 后端无独立详情端点，用 page 查询过滤
					const res = await getCommissionPage({ commissionId: this.commissionId, pageNum: 1, pageSize: 1 })
					const rows = res.data?.list || res.data?.records || []
					this.detail = rows[0] || {}
					this.approvalNodes = this.detail.approvalNodes || this.buildDefaultNodes(this.detail)
				} catch (err) {
					console.error(err)
				}
			},
			buildDefaultNodes(detail) {
				if (!detail) return []
				const nodes = [
					{ name: '提交', status: 1, handler: detail.creator || '系统', time: detail.createTime, comment: '' },
					{ name: '财务初审', status: detail.status >= 1 ? 1 : (detail.status === 9 ? 9 : 0), handler: detail.auditor || '财务', time: detail.auditTime, comment: detail.auditRemark }
				]
				if (detail.status === 2) {
					nodes.push({ name: '已结算', status: 1, handler: '系统', time: detail.settleTime || '', comment: '' })
				}
				return nodes
			},
			async loadChangelog() {
				try {
					const res = await getCommissionChangelog(this.commissionId)
					this.changelog = res.data || []
				} catch (err) {
					this.changelog = []
				}
			},
			openAuditDialog(action) {
				this.auditAction = action
				this.auditRemark = ''
				this.showAudit = true
			},
			async submitAudit() {
				if (!this.auditRemark.trim()) {
					return uni.showToast({ title: '请填写审核意见', icon: 'none' })
				}
				try {
					await auditCommission({
						commissionId: Number(this.commissionId),
						auditStatus: this.auditAction,
						auditRemark: this.auditRemark.trim()
					})
					uni.showToast({ title: '提交成功', icon: 'success' })
					this.showAudit = false
					this.loadDetail()
					this.loadChangelog()
				} catch (err) {
					console.error(err)
				}
			}
		}
	}
</script>

<style lang="scss" scoped>
	.page { min-height: 100vh; min-height: 100dvh; background: #F0F0F0; display: flex; flex-direction: column; }
	.content { flex: 1; padding-bottom: 40rpx; }
	.card {
		margin: 20rpx 20rpx 0; background: #FFF; border-radius: 16rpx; padding: 24rpx;
	}
	.card-title { font-size: 28rpx; font-weight: 600; color: #1A1A1A; margin-bottom: 16rpx; }
	.info-row {
		display: flex; justify-content: space-between; align-items: center; padding: 12rpx 0;
		border-bottom: 1rpx solid #F8F8F8;
		&:last-child { border-bottom: none; }
	}
	.info-label { font-size: 26rpx; color: #999; }
	.info-value { font-size: 26rpx; color: #333; }
	.amount { color: #FA8C16; font-weight: 600; }
	.status-tag {
		padding: 4rpx 16rpx; border-radius: 20rpx; font-size: 20rpx;
		&.status-pending { background: #E6F7FF; color: #1890FF; }
		&.status-audited { background: #F6FFED; color: #52C41A; }
		&.status-settled { background: #E6FFFB; color: #13C2C2; }
		&.status-rejected { background: #FFF1F0; color: #F5222D; }
	}
	.approval-flow { padding: 8rpx 0; }
	.flow-item {
		position: relative; display: flex; align-items: flex-start; padding-bottom: 24rpx; padding-left: 32rpx;
	}
	.flow-dot {
		position: absolute; left: 0; top: 8rpx; width: 16rpx; height: 16rpx; border-radius: 50%;
		background: #DDD;
		&.active { background: #07C160; }
		&.pending { background: #1890FF; }
		&.rejected { background: #F5222D; }
	}
	.flow-line {
		position: absolute; left: 7rpx; top: 24rpx; bottom: 0; width: 2rpx; background: #E8E8E8;
		&.active { background: #B7EACF; }
	}
	.flow-info { flex: 1; }
	.flow-name { font-size: 26rpx; color: #333; font-weight: 500; display: block; }
	.flow-desc { font-size: 22rpx; color: #999; display: block; margin-top: 6rpx; }
	.flow-comment { font-size: 22rpx; color: #FA8C16; display: block; margin-top: 4rpx; }
	.approval-empty { text-align: center; padding: 24rpx 0; text { font-size: 24rpx; color: #CCC; } }
	.empty-tip { padding: 24rpx 0; text-align: center; text { font-size: 24rpx; color: #CCC; } }
	.log-item {
		padding: 12rpx 0; border-bottom: 1rpx solid #F8F8F8;
		&:last-child { border-bottom: none; }
		.log-action { font-size: 26rpx; color: #333; display: block; }
		.log-time { font-size: 22rpx; color: #999; display: block; margin-top: 4rpx; }
		.log-detail { font-size: 22rpx; color: #666; display: block; margin-top: 4rpx; }
	}
	.bottom-bar {
		display: flex; gap: 20rpx; padding: 16rpx 20rpx;
		padding-bottom: calc(16rpx + env(safe-area-inset-bottom));
		background: #FFF; border-top: 1rpx solid #F0F0F0;
	}
	.btn-reject, .btn-approve {
		flex: 1; height: 80rpx; line-height: 80rpx; font-size: 28rpx; border-radius: 40rpx;
	}
	.btn-reject { background: #FFF; color: #F5222D; border: 1rpx solid #F5222D; }
	.btn-approve { background: #07C160; color: #FFF; border: none; }
	.btn-approve::after, .btn-reject::after { border: none; }
	.audit-popup {
		width: 600rpx; padding: 32rpx 24rpx; background: #FFF; border-radius: 16rpx;
	}
	.audit-title { font-size: 30rpx; font-weight: 600; color: #1A1A1A; text-align: center; margin-bottom: 24rpx; }
	.audit-input {
		width: 100%; height: 200rpx; padding: 16rpx; box-sizing: border-box;
		border: 1rpx solid #E8E8E8; border-radius: 8rpx; font-size: 26rpx;
	}
	.audit-btns { display: flex; gap: 16rpx; margin-top: 24rpx; }
	.audit-cancel, .audit-confirm {
		flex: 1; height: 72rpx; line-height: 72rpx; font-size: 26rpx; border-radius: 36rpx;
	}
	.audit-cancel { background: #F5F5F5; color: #666; }
	.audit-confirm { background: #07C160; color: #FFF; }
	.audit-cancel::after, .audit-confirm::after { border: none; }
</style>
