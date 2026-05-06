<template>
	<view class="page">
		<scroll-view scroll-y class="content">
			<view class="card">
				<view class="card-title">基本信息</view>
				<view class="info-row">
					<text class="info-label">项目名称</text>
					<text class="info-value">{{ detail.projectName || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">开发商</text>
					<text class="info-value">{{ detail.developerName || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">地址</text>
					<text class="info-value">{{ detail.address || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">状态</text>
					<text class="info-value">{{ getStatusText(detail.status) }}</text>
				</view>
			</view>

			<view class="card" v-if="detail.description">
				<view class="card-title">项目介绍</view>
				<text class="desc-text">{{ detail.description }}</text>
			</view>

			<view class="card">
				<view class="card-title">当前佣金规则</view>
				<view class="empty-tip" v-if="!activeRule">
					<text>暂无生效规则</text>
				</view>
				<view v-else>
					<view class="info-row">
						<text class="info-label">基础佣金率</text>
						<text class="info-value">{{ activeRule.baseRate ? activeRule.baseRate + '%' : '--' }}</text>
					</view>
					<view class="info-row">
						<text class="info-label">阶梯规则</text>
						<text class="info-value">{{ activeRule.tierDesc || '--' }}</text>
					</view>
					<view class="info-row">
						<text class="info-label">生效日期</text>
						<text class="info-value">{{ activeRule.effectiveDate || '--' }}</text>
					</view>
				</view>
			</view>

			<view class="card" v-if="ruleVersions.length">
				<view class="card-title">历史版本</view>
				<view class="version-item" v-for="(v, i) in ruleVersions" :key="i">
					<text class="ver-name">v{{ v.version || (i + 1) }}</text>
					<text class="ver-time">{{ v.createTime || '--' }}</text>
					<text class="ver-status">{{ v.approved ? '已批准' : '待审批' }}</text>
				</view>
			</view>
		</scroll-view>
	</view>
</template>

<script>
	import { getProjectDetail, getActiveProjectCommissionRule, getProjectCommissionRuleVersions } from '../../utils/api.js'

	export default {
		data() {
			return {
				projectId: '',
				detail: {},
				activeRule: null,
				ruleVersions: []
			}
		},
		onLoad(opts) {
			this.projectId = opts.id
		},
		onShow() {
			if (this.projectId) {
				this.loadDetail()
				this.loadRule()
				this.loadVersions()
			}
		},
		methods: {
			getStatusText(status) {
				const map = { 0: '筹备中', 1: '在售', 2: '已售罄', 9: '停售' }
				return map[status] || '--'
			},
			async loadDetail() {
				try {
					const res = await getProjectDetail(this.projectId)
					this.detail = res.data || {}
				} catch (err) { console.error(err) }
			},
			async loadRule() {
				try {
					const res = await getActiveProjectCommissionRule(this.projectId)
					this.activeRule = res.data || null
				} catch (e) { this.activeRule = null }
			},
			async loadVersions() {
				try {
					const res = await getProjectCommissionRuleVersions(this.projectId)
					this.ruleVersions = res.data || []
				} catch (e) { this.ruleVersions = [] }
			}
		}
	}
</script>

<style lang="scss" scoped>
	.page { min-height: 100vh; min-height: 100dvh; background: #F0F0F0; }
	.content { padding-bottom: 40rpx; }
	.card { margin: 20rpx 20rpx 0; background: #FFF; border-radius: 16rpx; padding: 24rpx; }
	.card-title { font-size: 28rpx; font-weight: 600; color: #1A1A1A; margin-bottom: 16rpx; }
	.info-row {
		display: flex; justify-content: space-between; align-items: center; padding: 12rpx 0;
		border-bottom: 1rpx solid #F8F8F8;
		&:last-child { border-bottom: none; }
	}
	.info-label { font-size: 26rpx; color: #999; }
	.info-value { font-size: 26rpx; color: #333; }
	.desc-text { font-size: 26rpx; color: #333; line-height: 1.6; }
	.empty-tip { padding: 24rpx 0; text-align: center; text { font-size: 24rpx; color: #CCC; } }
	.version-item {
		display: flex; justify-content: space-between; align-items: center;
		padding: 12rpx 0; border-bottom: 1rpx solid #F8F8F8;
		&:last-child { border-bottom: none; }
		.ver-name { font-size: 26rpx; color: #333; font-weight: 500; }
		.ver-time { font-size: 22rpx; color: #999; }
		.ver-status { font-size: 22rpx; color: #07C160; }
	}
</style>
