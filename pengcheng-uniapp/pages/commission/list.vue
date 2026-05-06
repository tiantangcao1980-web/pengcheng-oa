<template>
	<view class="page">
		<!-- 筛选栏 -->
		<view class="filter-bar">
			<picker :range="statusList" range-key="label" @change="onStatusChange">
				<view class="filter-picker">
					<text>{{ selectedStatusLabel }}</text>
					<u-icon name="arrow-down" color="#999" size="12"></u-icon>
				</view>
			</picker>
			<picker :range="periodList" range-key="label" @change="onPeriodChange">
				<view class="filter-picker">
					<text>{{ selectedPeriodLabel }}</text>
					<u-icon name="arrow-down" color="#999" size="12"></u-icon>
				</view>
			</picker>
			<input class="filter-input" v-model="filter.keyword" placeholder="搜索房号/客户" @confirm="onSearch" />
		</view>

		<!-- 列表 -->
		<scroll-view scroll-y class="list-scroll" @scrolltolower="loadMore"
			refresher-enabled :refresher-triggered="refreshing" @refresherrefresh="onRefresh">
			<view class="commission-item" v-for="item in list" :key="item.id" @tap="goDetail(item)">
				<view class="item-top">
					<text class="item-title">{{ item.projectName || '项目' }} · {{ item.roomNo || '--' }}</text>
					<view class="item-status" :class="getStatusClass(item.status)">
						<text>{{ getStatusText(item.status) }}</text>
					</view>
				</view>
				<view class="item-row">
					<text class="row-label">客户</text>
					<text class="row-value">{{ item.customerName || '--' }}</text>
				</view>
				<view class="item-row">
					<text class="row-label">应结佣金</text>
					<text class="row-value amount">¥ {{ item.commissionAmount || '0.00' }}</text>
				</view>
				<view class="item-row">
					<text class="row-label">期次</text>
					<text class="row-value">{{ item.period || '--' }}</text>
				</view>
				<view class="item-row" v-if="item.auditNode">
					<text class="row-label">当前节点</text>
					<text class="row-value node">{{ item.auditNode }}</text>
				</view>
			</view>

			<view class="load-tip" v-if="loading"><text>加载中...</text></view>
			<view class="load-tip" v-else-if="noMore && list.length > 0"><text>没有更多了</text></view>
			<view class="empty-state" v-if="!loading && list.length === 0">
				<u-icon name="rmb-circle" color="#D0D0D0" size="56"></u-icon>
				<text class="empty-text">暂无佣金记录</text>
				<text class="empty-tip">请联系财务或管理员录入</text>
			</view>
		</scroll-view>
	</view>
</template>

<script>
	import { getCommissionPage } from '../../utils/api.js'

	export default {
		data() {
			return {
				filter: { status: '', period: '', keyword: '' },
				statusList: [
					{ label: '全部状态', value: '' },
					{ label: '待审核', value: 0 },
					{ label: '已审核', value: 1 },
					{ label: '已结算', value: 2 },
					{ label: '已驳回', value: 9 }
				],
				periodList: [
					{ label: '全部期次', value: '' },
					{ label: '本月', value: 'current' },
					{ label: '上月', value: 'last' },
					{ label: '本季度', value: 'quarter' }
				],
				selectedStatusLabel: '全部状态',
				selectedPeriodLabel: '全部期次',
				list: [],
				page: 1,
				pageSize: 20,
				loading: false,
				noMore: false,
				refreshing: false
			}
		},
		onShow() {
			this.resetAndLoad()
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
			onStatusChange(e) {
				const item = this.statusList[e.detail.value]
				this.filter.status = item.value
				this.selectedStatusLabel = item.label
				this.resetAndLoad()
			},
			onPeriodChange(e) {
				const item = this.periodList[e.detail.value]
				this.filter.period = item.value
				this.selectedPeriodLabel = item.label
				this.resetAndLoad()
			},
			onSearch() { this.resetAndLoad() },
			resetAndLoad() {
				this.page = 1
				this.noMore = false
				this.list = []
				this.loadList()
			},
			async loadList() {
				if (this.loading || this.noMore) return
				this.loading = true
				try {
					const res = await getCommissionPage({
						status: this.filter.status === '' ? undefined : this.filter.status,
						period: this.filter.period || undefined,
						keyword: this.filter.keyword || undefined,
						pageNum: this.page,
						pageSize: this.pageSize
					})
					const rows = res.data?.list || res.data?.records || res.data || []
					if (!Array.isArray(rows) || rows.length < this.pageSize) this.noMore = true
					this.list = this.page === 1 ? (rows || []) : [...this.list, ...(rows || [])]
					this.page++
				} catch (err) {
					console.error('[commission/list] loadList error:', err)
				} finally {
					this.loading = false
					this.refreshing = false
				}
			},
			loadMore() { this.loadList() },
			onRefresh() { this.refreshing = true; this.resetAndLoad() },
			goDetail(item) {
				uni.navigateTo({ url: `/pages/commission/detail?id=${item.id}` })
			}
		}
	}
</script>

<style lang="scss" scoped>
	.page { min-height: 100vh; min-height: 100dvh; background: #F0F0F0; display: flex; flex-direction: column; }
	.filter-bar {
		display: flex; padding: 16rpx 20rpx; background: #FFF; gap: 16rpx;
		border-bottom: 1rpx solid #F0F0F0;
	}
	.filter-input {
		flex: 1; height: 64rpx; background: #F5F5F5; border-radius: 8rpx;
		padding: 0 16rpx; font-size: 26rpx;
	}
	.filter-picker {
		display: flex; align-items: center; height: 64rpx; padding: 0 16rpx;
		background: #F5F5F5; border-radius: 8rpx; gap: 8rpx;
		text { font-size: 24rpx; color: #666; white-space: nowrap; }
	}
	.list-scroll { flex: 1; }
	.commission-item {
		margin: 16rpx 20rpx 0; background: #FFF; border-radius: 12rpx; padding: 24rpx;
		&:active { background: #FAFAFA; }
	}
	.item-top { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12rpx; }
	.item-title { font-size: 30rpx; font-weight: 600; color: #1A1A1A; }
	.item-status {
		padding: 4rpx 16rpx; border-radius: 20rpx; font-size: 20rpx;
		&.status-pending { background: #E6F7FF; color: #1890FF; }
		&.status-audited { background: #F6FFED; color: #52C41A; }
		&.status-settled { background: #E6FFFB; color: #13C2C2; }
		&.status-rejected { background: #FFF1F0; color: #F5222D; }
	}
	.item-row { display: flex; padding: 6rpx 0; }
	.row-label { font-size: 24rpx; color: #999; width: 160rpx; }
	.row-value { font-size: 26rpx; color: #333; flex: 1; }
	.row-value.amount { color: #FA8C16; font-weight: 600; }
	.row-value.node { color: #07C160; }
	.load-tip { text-align: center; padding: 24rpx; text { font-size: 24rpx; color: #CCC; } }
	.empty-state {
		display: flex; flex-direction: column; align-items: center; padding: 140rpx 0;
		.empty-text { font-size: 28rpx; color: #999; margin-top: 20rpx; }
		.empty-tip { font-size: 22rpx; color: #C0C0C0; margin-top: 8rpx; }
	}
</style>
