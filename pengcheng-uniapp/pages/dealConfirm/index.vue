<template>
	<view class="page">
		<scroll-view scroll-y class="content">
			<view class="card">
				<view class="card-title">客户信息</view>
				<view class="info-row">
					<text class="info-label">客户</text>
					<text class="info-value">{{ customer.customerName || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">联系方式</text>
					<text class="info-value">{{ customer.phoneMasked || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">报备项目</text>
					<text class="info-value">{{ customer.projectName || '--' }}</text>
				</view>
			</view>

			<view class="card">
				<view class="card-title">成交确认</view>
				<view class="form-item">
					<text class="form-label">成交房号 <text class="required">*</text></text>
					<input class="form-input" v-model="dealForm.roomNo" placeholder="请输入" />
				</view>
				<view class="form-item">
					<text class="form-label">成交金额（元）<text class="required">*</text></text>
					<input class="form-input" v-model="dealForm.dealAmount" type="digit" placeholder="请输入" />
				</view>
				<view class="form-item">
					<text class="form-label">成交时间 <text class="required">*</text></text>
					<picker mode="datetime" @change="e => dealForm.dealTime = e.detail.value">
						<view class="picker-value">
							<text :class="{ placeholder: !dealForm.dealTime }">{{ dealForm.dealTime || '请选择' }}</text>
						</view>
					</picker>
				</view>
				<view class="form-item">
					<text class="form-label">签约状态</text>
					<picker :range="signStatusList" range-key="label" @change="onSignStatusChange">
						<view class="picker-value">
							<text :class="{ placeholder: !dealForm.signStatusLabel }">{{ dealForm.signStatusLabel || '请选择' }}</text>
						</view>
					</picker>
				</view>
				<view class="form-item">
					<text class="form-label">认购类型</text>
					<picker :range="subscribeTypes" range-key="label" @change="onSubscribeTypeChange">
						<view class="picker-value">
							<text :class="{ placeholder: !dealForm.subscribeTypeLabel }">{{ dealForm.subscribeTypeLabel || '请选择' }}</text>
						</view>
					</picker>
				</view>
				<view class="form-item">
					<text class="form-label">备注</text>
					<textarea class="form-textarea" v-model="dealForm.remark" placeholder="请输入（选填）" />
				</view>
			</view>

			<view class="warning-card">
				<u-icon name="info-circle" color="#FA8C16" size="14"></u-icon>
				<text>提交后将进入财务初审流程，确认信息无误。</text>
			</view>
		</scroll-view>

		<view class="bottom-bar">
			<button class="btn-cancel" @tap="goBack">取消</button>
			<button class="btn-confirm" :disabled="submitting" @tap="submitConfirm">
				{{ submitting ? '提交中...' : '确认成交' }}
			</button>
		</view>
	</view>
</template>

<script>
	import { getCustomerDetail, confirmCustomerDeal } from '../../utils/api.js'

	export default {
		data() {
			return {
				customerId: '',
				customer: {},
				submitting: false,
				dealForm: {
					roomNo: '', dealAmount: '', dealTime: '',
					signStatus: '', signStatusLabel: '',
					subscribeType: '', subscribeTypeLabel: '',
					remark: ''
				},
				signStatusList: [{ label: '已签约', value: 1 }, { label: '未签约', value: 2 }],
				subscribeTypes: [{ label: '小订', value: 1 }, { label: '大定', value: 2 }]
			}
		},
		onLoad(opts) {
			this.customerId = opts.id
			if (this.customerId) this.loadCustomer()
		},
		methods: {
			async loadCustomer() {
				try {
					const res = await getCustomerDetail(this.customerId)
					const detail = res.data || {}
					this.customer = detail.reportInfo || detail
				} catch (err) { console.error(err) }
			},
			onSignStatusChange(e) {
				const item = this.signStatusList[e.detail.value]
				if (!item) return
				this.dealForm.signStatus = item.value
				this.dealForm.signStatusLabel = item.label
			},
			onSubscribeTypeChange(e) {
				const item = this.subscribeTypes[e.detail.value]
				if (!item) return
				this.dealForm.subscribeType = item.value
				this.dealForm.subscribeTypeLabel = item.label
			},
			async submitConfirm() {
				if (!this.dealForm.roomNo) return uni.showToast({ title: '请输入成交房号', icon: 'none' })
				if (!this.dealForm.dealAmount) return uni.showToast({ title: '请输入成交金额', icon: 'none' })
				if (!this.dealForm.dealTime) return uni.showToast({ title: '请选择成交时间', icon: 'none' })
				this.submitting = true
				try {
					await confirmCustomerDeal(this.customerId, {
						roomNo: this.dealForm.roomNo,
						dealAmount: this.dealForm.dealAmount,
						dealTime: this.dealForm.dealTime.replace(' ', 'T'),
						signStatus: this.dealForm.signStatus || 2,
						subscribeType: this.dealForm.subscribeType || 1,
						remark: this.dealForm.remark
					})
					uni.showToast({ title: '提交成功', icon: 'success' })
					setTimeout(() => uni.navigateBack(), 800)
				} catch (err) {
					uni.showToast({ title: err?.message || '提交失败', icon: 'none' })
				} finally {
					this.submitting = false
				}
			},
			goBack() { uni.navigateBack() }
		}
	}
</script>

<style lang="scss" scoped>
	.page { min-height: 100vh; min-height: 100dvh; background: #F0F0F0; display: flex; flex-direction: column; }
	.content { flex: 1; padding-bottom: 40rpx; }
	.card { margin: 20rpx 20rpx 0; background: #FFF; border-radius: 16rpx; padding: 24rpx; }
	.card-title { font-size: 28rpx; font-weight: 600; color: #1A1A1A; margin-bottom: 16rpx; }
	.info-row {
		display: flex; justify-content: space-between; align-items: center; padding: 12rpx 0;
		border-bottom: 1rpx solid #F8F8F8;
		&:last-child { border-bottom: none; }
	}
	.info-label { font-size: 26rpx; color: #999; }
	.info-value { font-size: 26rpx; color: #333; }
	.form-item { margin-bottom: 20rpx; }
	.form-label { font-size: 26rpx; color: #666; margin-bottom: 8rpx; display: block; }
	.required { color: #F5222D; margin-left: 4rpx; }
	.form-input {
		height: 72rpx; font-size: 28rpx; color: #1A1A1A;
		border: 1rpx solid #E8E8E8; border-radius: 8rpx; padding: 0 16rpx;
	}
	.form-textarea {
		width: 100%; height: 120rpx; padding: 16rpx; box-sizing: border-box;
		border: 1rpx solid #E8E8E8; border-radius: 8rpx; font-size: 26rpx;
	}
	.picker-value {
		height: 72rpx; display: flex; align-items: center;
		border: 1rpx solid #E8E8E8; border-radius: 8rpx; padding: 0 16rpx;
		font-size: 28rpx; color: #1A1A1A;
	}
	.placeholder { color: #C0C0C0; }
	.warning-card {
		margin: 20rpx; padding: 16rpx; background: #FFFBE6; border-radius: 8rpx;
		display: flex; align-items: center; gap: 8rpx;
		text { font-size: 24rpx; color: #FA8C16; flex: 1; }
	}
	.bottom-bar {
		display: flex; gap: 20rpx; padding: 16rpx 20rpx;
		padding-bottom: calc(16rpx + env(safe-area-inset-bottom));
		background: #FFF; border-top: 1rpx solid #F0F0F0;
	}
	.btn-cancel, .btn-confirm {
		flex: 1; height: 80rpx; line-height: 80rpx; font-size: 28rpx; border-radius: 40rpx;
	}
	.btn-cancel { background: #F5F5F5; color: #666; border: none; }
	.btn-confirm { background: #07C160; color: #FFF; border: none; }
	.btn-cancel::after, .btn-confirm::after { border: none; }
</style>
