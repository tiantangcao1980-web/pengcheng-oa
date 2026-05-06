<template>
	<view class="page">
		<!-- 顶部统计 -->
		<view class="stats-bar" v-if="stats">
			<view class="stat-item">
				<text class="stat-value">¥ {{ stats.totalPlanned || '0.00' }}</text>
				<text class="stat-label">计划应收</text>
			</view>
			<view class="stat-item">
				<text class="stat-value">¥ {{ stats.totalReceived || '0.00' }}</text>
				<text class="stat-label">已收</text>
			</view>
			<view class="stat-item">
				<text class="stat-value warn">¥ {{ stats.totalOverdue || '0.00' }}</text>
				<text class="stat-label">逾期</text>
			</view>
		</view>

		<!-- 筛选栏 -->
		<view class="filter-bar">
			<picker :range="statusList" range-key="label" @change="onStatusChange">
				<view class="filter-picker">
					<text>{{ selectedStatusLabel }}</text>
					<u-icon name="arrow-down" color="#999" size="12"></u-icon>
				</view>
			</picker>
			<view class="filter-picker" :class="{ active: filter.overdueOnly }" @tap="toggleOverdue">
				<text>{{ filter.overdueOnly ? '✓ 仅看逾期' : '仅看逾期' }}</text>
			</view>
		</view>

		<!-- 列表 -->
		<scroll-view scroll-y class="list-scroll" @scrolltolower="loadMore"
			refresher-enabled :refresher-triggered="refreshing" @refresherrefresh="onRefresh">
			<view class="receivable-item" v-for="item in list" :key="item.id" @tap="goDetail(item)">
				<view class="item-top">
					<text class="item-title">{{ item.projectName || '项目' }} · {{ item.roomNo || '--' }}</text>
					<view class="item-status overdue-badge" v-if="isOverdue(item)">
						<text>逾期</text>
					</view>
					<view class="item-status status-pending" v-else-if="item.status === 0">
						<text>待收款</text>
					</view>
					<view class="item-status status-done" v-else-if="item.status === 1">
						<text>已结清</text>
					</view>
					<view class="item-status status-partial" v-else-if="item.status === 2">
						<text>部分到账</text>
					</view>
				</view>
				<view class="item-row">
					<text class="row-label">第 {{ item.installmentNo || 1 }} 期</text>
					<text class="row-value amount">¥ {{ item.plannedAmount || '0.00' }}</text>
				</view>
				<view class="item-row">
					<text class="row-label">应收日期</text>
					<text class="row-value" :class="{ overdue: isOverdue(item) }">{{ item.dueDate || '--' }}</text>
				</view>
				<view class="item-row">
					<text class="row-label">已到账</text>
					<text class="row-value">¥ {{ item.receivedAmount || '0.00' }}</text>
				</view>
				<view class="overdue-tip" v-if="isOverdue(item)">
					<u-icon name="error-circle-fill" color="#F5222D" size="14"></u-icon>
					<text>已逾期 {{ overdueDays(item) }} 天</text>
				</view>
			</view>

			<view class="load-tip" v-if="loading"><text>加载中...</text></view>
			<view class="load-tip" v-else-if="noMore && list.length > 0"><text>没有更多了</text></view>
			<view class="empty-state" v-if="!loading && list.length === 0">
				<u-icon name="bag" color="#D0D0D0" size="56"></u-icon>
				<text class="empty-text">暂无应收记录</text>
			</view>
		</scroll-view>
	</view>
</template>

<script>
	import { pageReceivablePlans, getReceivableStats } from '../../utils/api.js'

	export default {
		data() {
			return {
				filter: { status: '', overdueOnly: false },
				statusList: [
					{ label: '全部状态', value: '' },
					{ label: '待收款', value: 0 },
					{ label: '已结清', value: 1 },
					{ label: '部分到账', value: 2 }
				],
				selectedStatusLabel: '全部状态',
				stats: null,
				list: [],
				page: 1,
				pageSize: 20,
				loading: false,
				noMore: false,
				refreshing: false
			}
		},
		onShow() {
			this.loadStats()
			this.resetAndLoad()
		},
		methods: {
			isOverdue(item) {
				if (!item || item.status === 1) return false
				if (item.overdueFlag === true || item.isOverdue === true) return true
				if (!item.dueDate) return false
				const due = new Date(String(item.dueDate).replace(' ', 'T'))
				return Number.isFinite(due.getTime()) && due.getTime() < Date.now()
			},
			overdueDays(item) {
				if (!item.dueDate) return 0
				const due = new Date(String(item.dueDate).replace(' ', 'T'))
				if (!Number.isFinite(due.getTime())) return 0
				return Math.max(0, Math.floor((Date.now() - due.getTime()) / 86400000))
			},
			async loadStats() {
				try {
					const res = await getReceivableStats()
					this.stats = res.data || null
				} catch (e) {
					this.stats = null
				}
			},
			onStatusChange(e) {
				const item = this.statusList[e.detail.value]
				this.filter.status = item.value
				this.selectedStatusLabel = item.label
				this.resetAndLoad()
			},
			toggleOverdue() {
				this.filter.overdueOnly = !this.filter.overdueOnly
				this.resetAndLoad()
			},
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
					const res = await pageReceivablePlans({
						status: this.filter.status === '' ? undefined : this.filter.status,
						overdueOnly: this.filter.overdueOnly || undefined,
						pageNum: this.page,
						pageSize: this.pageSize
					})
					const rows = res.data?.list || res.data?.records || res.data || []
					if (!Array.isArray(rows) || rows.length < this.pageSize) this.noMore = true
					this.list = this.page === 1 ? (rows || []) : [...this.list, ...(rows || [])]
					this.page++
				} catch (err) {
					console.error('[receivable/list] error:', err)
				} finally {
					this.loading = false
					this.refreshing = false
				}
			},
			loadMore() { this.loadList() },
			onRefresh() { this.refreshing = true; this.loadStats(); this.resetAndLoad() },
			goDetail(item) {
				uni.navigateTo({ url: `/pages/receivable/detail?id=${item.id}` })
			}
		}
	}
</script>

<style lang="scss" scoped>
	.page { min-height: 100vh; min-height: 100dvh; background: #F0F0F0; display: flex; flex-direction: column; }
	.stats-bar {
		display: flex; padding: 24rpx; background: #FFF;
		border-bottom: 1rpx solid #F0F0F0;
	}
	.stat-item { flex: 1; display: flex; flex-direction: column; align-items: center; }
	.stat-value { font-size: 30rpx; font-weight: 600; color: #1A1A1A; }
	.stat-value.warn { color: #F5222D; }
	.stat-label { font-size: 22rpx; color: #999; margin-top: 4rpx; }
	.filter-bar {
		display: flex; padding: 16rpx 20rpx; background: #FFF; gap: 16rpx;
		border-bottom: 1rpx solid #F0F0F0;
	}
	.filter-picker {
		display: flex; align-items: center; height: 64rpx; padding: 0 16rpx;
		background: #F5F5F5; border-radius: 8rpx; gap: 8rpx;
		text { font-size: 24rpx; color: #666; white-space: nowrap; }
		&.active { background: #FFF1F0; text { color: #F5222D; } }
	}
	.list-scroll { flex: 1; }
	.receivable-item {
		margin: 16rpx 20rpx 0; background: #FFF; border-radius: 12rpx; padding: 24rpx;
		&:active { background: #FAFAFA; }
	}
	.item-top { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12rpx; }
	.item-title { font-size: 30rpx; font-weight: 600; color: #1A1A1A; }
	.item-status {
		padding: 4rpx 16rpx; border-radius: 20rpx; font-size: 20rpx;
		&.status-pending { background: #E6F7FF; color: #1890FF; }
		&.status-done { background: #F6FFED; color: #52C41A; }
		&.status-partial { background: #FFF7E6; color: #FA8C16; }
		&.overdue-badge { background: #FFF1F0; color: #F5222D; }
	}
	.item-row { display: flex; padding: 6rpx 0; }
	.row-label { font-size: 24rpx; color: #999; width: 160rpx; }
	.row-value { font-size: 26rpx; color: #333; flex: 1; }
	.row-value.amount { color: #FA8C16; font-weight: 600; }
	.row-value.overdue { color: #F5222D; }
	.overdue-tip {
		display: flex; align-items: center; gap: 8rpx; margin-top: 12rpx;
		padding: 8rpx 16rpx; background: #FFF1F0; border-radius: 8rpx;
		text { font-size: 22rpx; color: #F5222D; }
	}
	.load-tip { text-align: center; padding: 24rpx; text { font-size: 24rpx; color: #CCC; } }
	.empty-state {
		display: flex; flex-direction: column; align-items: center; padding: 140rpx 0;
		.empty-text { font-size: 28rpx; color: #999; margin-top: 20rpx; }
	}
</style>
