<template>
	<view class="page">
		<view class="filter-bar">
			<input class="filter-input" v-model="filter.keyword" placeholder="搜索项目名称" @confirm="onSearch" />
		</view>
		<scroll-view scroll-y class="list-scroll" @scrolltolower="loadMore"
			refresher-enabled :refresher-triggered="refreshing" @refresherrefresh="onRefresh">
			<view class="project-item" v-for="item in list" :key="item.id" @tap="goDetail(item)">
				<view class="item-top">
					<text class="item-title">{{ item.projectName || '--' }}</text>
					<text class="item-status" :class="getStatusClass(item.status)">{{ getStatusText(item.status) }}</text>
				</view>
				<view class="item-row">
					<text class="row-label">开发商</text>
					<text class="row-value">{{ item.developerName || '--' }}</text>
				</view>
				<view class="item-row">
					<text class="row-label">地址</text>
					<text class="row-value ellipsis">{{ item.address || '--' }}</text>
				</view>
				<view class="item-row">
					<text class="row-label">佣金率</text>
					<text class="row-value">{{ item.commissionRate ? item.commissionRate + '%' : '--' }}</text>
				</view>
			</view>
			<view class="load-tip" v-if="loading"><text>加载中...</text></view>
			<view class="load-tip" v-else-if="noMore && list.length > 0"><text>没有更多了</text></view>
			<view class="empty-state" v-if="!loading && list.length === 0">
				<u-icon name="home" color="#D0D0D0" size="56"></u-icon>
				<text class="empty-text">暂无项目</text>
			</view>
		</scroll-view>
	</view>
</template>

<script>
	import { getProjectPage } from '../../utils/api.js'

	export default {
		data() {
			return {
				filter: { keyword: '' },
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
				const map = { 0: '筹备中', 1: '在售', 2: '已售罄', 9: '停售' }
				return map[status] || '--'
			},
			getStatusClass(status) {
				const map = { 0: 'status-pending', 1: 'status-sale', 2: 'status-done', 9: 'status-off' }
				return map[status] || 'status-pending'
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
					const res = await getProjectPage({
						keyword: this.filter.keyword || undefined,
						pageNum: this.page,
						pageSize: this.pageSize
					})
					const rows = res.data?.list || res.data?.records || res.data || []
					if (!Array.isArray(rows) || rows.length < this.pageSize) this.noMore = true
					this.list = this.page === 1 ? (rows || []) : [...this.list, ...(rows || [])]
					this.page++
				} catch (err) {
					console.error('[project/list] error:', err)
				} finally {
					this.loading = false
					this.refreshing = false
				}
			},
			loadMore() { this.loadList() },
			onRefresh() { this.refreshing = true; this.resetAndLoad() },
			goDetail(item) {
				uni.navigateTo({ url: `/pages/project/detail?id=${item.id}` })
			}
		}
	}
</script>

<style lang="scss" scoped>
	.page { min-height: 100vh; min-height: 100dvh; background: #F0F0F0; display: flex; flex-direction: column; }
	.filter-bar {
		display: flex; padding: 16rpx 20rpx; background: #FFF;
		border-bottom: 1rpx solid #F0F0F0;
	}
	.filter-input {
		flex: 1; height: 64rpx; background: #F5F5F5; border-radius: 8rpx;
		padding: 0 16rpx; font-size: 26rpx;
	}
	.list-scroll { flex: 1; }
	.project-item {
		margin: 16rpx 20rpx 0; background: #FFF; border-radius: 12rpx; padding: 24rpx;
		&:active { background: #FAFAFA; }
	}
	.item-top { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12rpx; }
	.item-title { font-size: 30rpx; font-weight: 600; color: #1A1A1A; }
	.item-status {
		padding: 4rpx 16rpx; border-radius: 20rpx; font-size: 20rpx;
		&.status-pending { background: #E6F7FF; color: #1890FF; }
		&.status-sale { background: #F6FFED; color: #52C41A; }
		&.status-done { background: #FFF7E6; color: #FA8C16; }
		&.status-off { background: #F5F5F5; color: #999; }
	}
	.item-row { display: flex; padding: 6rpx 0; }
	.row-label { font-size: 24rpx; color: #999; width: 160rpx; }
	.row-value { font-size: 26rpx; color: #333; flex: 1; }
	.row-value.ellipsis { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
	.load-tip { text-align: center; padding: 24rpx; text { font-size: 24rpx; color: #CCC; } }
	.empty-state {
		display: flex; flex-direction: column; align-items: center; padding: 140rpx 0;
		.empty-text { font-size: 28rpx; color: #999; margin-top: 20rpx; }
	}
</style>
