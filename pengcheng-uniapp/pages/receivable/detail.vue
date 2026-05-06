<template>
	<view class="page">
		<scroll-view scroll-y class="content">
			<view class="card">
				<view class="card-title">应收信息</view>
				<view class="info-row">
					<text class="info-label">项目</text>
					<text class="info-value">{{ detail.projectName || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">房号</text>
					<text class="info-value">{{ detail.roomNo || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">期次</text>
					<text class="info-value">第 {{ detail.installmentNo || 1 }} 期</text>
				</view>
				<view class="info-row">
					<text class="info-label">应收金额</text>
					<text class="info-value amount">¥ {{ detail.plannedAmount || '0.00' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">应收日期</text>
					<text class="info-value" :class="{ overdue: isOverdue }">{{ detail.dueDate || '--' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">已到账</text>
					<text class="info-value">¥ {{ detail.receivedAmount || '0.00' }}</text>
				</view>
				<view class="info-row" v-if="isOverdue">
					<text class="info-label">逾期天数</text>
					<text class="info-value overdue">{{ overdueDays }} 天</text>
				</view>
			</view>

			<!-- 到账流水 -->
			<view class="card">
				<view class="card-header">
					<text class="card-title">到账流水</text>
					<text class="card-action" @tap="showRecordForm = true">+登记到账</text>
				</view>
				<view class="empty-tip" v-if="!records.length">
					<text>暂无到账记录</text>
				</view>
				<view class="record-item" v-for="(r, i) in records" :key="i">
					<view class="record-row">
						<text class="record-label">收款金额</text>
						<text class="record-amount">¥ {{ r.amount || '0.00' }}</text>
					</view>
					<view class="record-row">
						<text class="record-label">收款日期</text>
						<text class="record-value">{{ r.receivedDate || r.createTime || '--' }}</text>
					</view>
					<view class="record-row" v-if="r.payType">
						<text class="record-label">收款方式</text>
						<text class="record-value">{{ r.payType }}</text>
					</view>
					<view class="record-row" v-if="r.remark">
						<text class="record-label">备注</text>
						<text class="record-value">{{ r.remark }}</text>
					</view>
				</view>
			</view>
		</scroll-view>

		<!-- 登记到账弹窗 -->
		<u-popup :show="showRecordForm" mode="bottom" round="16" @close="showRecordForm = false">
			<view class="popup-content">
				<view class="popup-title">登记到账</view>
				<view class="form-item">
					<text class="form-label">收款金额</text>
					<input class="form-input" v-model="recordForm.amount" type="digit" placeholder="请输入金额" />
				</view>
				<view class="form-item">
					<text class="form-label">收款日期</text>
					<picker mode="date" @change="e => recordForm.receivedDate = e.detail.value">
						<view class="picker-value">
							<text :class="{ placeholder: !recordForm.receivedDate }">{{ recordForm.receivedDate || '请选择' }}</text>
						</view>
					</picker>
				</view>
				<view class="form-item">
					<text class="form-label">收款方式</text>
					<input class="form-input" v-model="recordForm.payType" placeholder="如：银行转账 / 微信" />
				</view>
				<view class="form-item">
					<text class="form-label">备注</text>
					<textarea class="form-textarea" v-model="recordForm.remark" placeholder="请输入备注（选填）" />
				</view>
				<button class="popup-btn" @tap="submitRecord">确认登记</button>
			</view>
		</u-popup>
	</view>
</template>

<script>
	import { listReceivableRecords, registerReceivableRecord, pageReceivablePlans } from '../../utils/api.js'

	export default {
		data() {
			return {
				planId: '',
				detail: {},
				records: [],
				showRecordForm: false,
				recordForm: { amount: '', receivedDate: '', payType: '', remark: '' }
			}
		},
		computed: {
			isOverdue() {
				if (!this.detail || this.detail.status === 1) return false
				if (this.detail.overdueFlag === true) return true
				if (!this.detail.dueDate) return false
				const due = new Date(String(this.detail.dueDate).replace(' ', 'T'))
				return Number.isFinite(due.getTime()) && due.getTime() < Date.now()
			},
			overdueDays() {
				if (!this.detail.dueDate) return 0
				const due = new Date(String(this.detail.dueDate).replace(' ', 'T'))
				if (!Number.isFinite(due.getTime())) return 0
				return Math.max(0, Math.floor((Date.now() - due.getTime()) / 86400000))
			}
		},
		onLoad(opts) {
			this.planId = opts.id
		},
		onShow() {
			if (this.planId) {
				this.loadDetail()
				this.loadRecords()
			}
		},
		methods: {
			async loadDetail() {
				try {
					const res = await pageReceivablePlans({ planId: this.planId, pageNum: 1, pageSize: 1 })
					const rows = res.data?.list || res.data?.records || []
					this.detail = rows[0] || {}
				} catch (err) {
					console.error(err)
				}
			},
			async loadRecords() {
				try {
					const res = await listReceivableRecords(this.planId)
					this.records = res.data || []
				} catch (err) {
					this.records = []
				}
			},
			async submitRecord() {
				if (!this.recordForm.amount) return uni.showToast({ title: '请输入收款金额', icon: 'none' })
				if (!this.recordForm.receivedDate) return uni.showToast({ title: '请选择收款日期', icon: 'none' })
				try {
					await registerReceivableRecord({
						planId: Number(this.planId),
						amount: this.recordForm.amount,
						receivedDate: this.recordForm.receivedDate,
						payType: this.recordForm.payType,
						remark: this.recordForm.remark
					})
					uni.showToast({ title: '登记成功', icon: 'success' })
					this.showRecordForm = false
					this.recordForm = { amount: '', receivedDate: '', payType: '', remark: '' }
					this.loadDetail()
					this.loadRecords()
				} catch (err) { console.error(err) }
			}
		}
	}
</script>

<style lang="scss" scoped>
	.page { min-height: 100vh; min-height: 100dvh; background: #F0F0F0; display: flex; flex-direction: column; }
	.content { flex: 1; padding-bottom: 40rpx; }
	.card { margin: 20rpx 20rpx 0; background: #FFF; border-radius: 16rpx; padding: 24rpx; }
	.card-header { display: flex; justify-content: space-between; align-items: center; }
	.card-title { font-size: 28rpx; font-weight: 600; color: #1A1A1A; margin-bottom: 16rpx; }
	.card-action { font-size: 26rpx; color: #07C160; margin-bottom: 16rpx; }
	.info-row {
		display: flex; justify-content: space-between; align-items: center; padding: 12rpx 0;
		border-bottom: 1rpx solid #F8F8F8;
		&:last-child { border-bottom: none; }
	}
	.info-label { font-size: 26rpx; color: #999; }
	.info-value { font-size: 26rpx; color: #333; }
	.info-value.amount { color: #FA8C16; font-weight: 600; }
	.info-value.overdue { color: #F5222D; }
	.empty-tip { padding: 24rpx 0; text-align: center; text { font-size: 24rpx; color: #CCC; } }
	.record-item {
		margin-top: 12rpx; background: #FAFAFA; border-radius: 8rpx; padding: 16rpx;
	}
	.record-row { display: flex; justify-content: space-between; padding: 4rpx 0; }
	.record-label { font-size: 24rpx; color: #999; }
	.record-value { font-size: 24rpx; color: #333; }
	.record-amount { font-size: 26rpx; color: #FA8C16; font-weight: 600; }
	.popup-content { padding: 32rpx 24rpx 48rpx; }
	.popup-title { font-size: 32rpx; font-weight: 600; color: #1A1A1A; text-align: center; margin-bottom: 32rpx; }
	.form-item { margin-bottom: 24rpx; }
	.form-label { font-size: 26rpx; color: #666; margin-bottom: 8rpx; display: block; }
	.form-input {
		height: 72rpx; font-size: 28rpx; color: #1A1A1A;
		border: 1rpx solid #E8E8E8; border-radius: 8rpx; padding: 0 16rpx;
	}
	.form-textarea {
		width: 100%; height: 140rpx; font-size: 28rpx; color: #1A1A1A; padding: 16rpx;
		border: 1rpx solid #E8E8E8; border-radius: 8rpx; box-sizing: border-box;
	}
	.picker-value {
		height: 72rpx; display: flex; align-items: center;
		border: 1rpx solid #E8E8E8; border-radius: 8rpx; padding: 0 16rpx;
		font-size: 28rpx; color: #1A1A1A;
	}
	.placeholder { color: #C0C0C0; }
	.popup-btn {
		margin-top: 32rpx; height: 88rpx; line-height: 88rpx;
		background: #07C160; color: #FFF; font-size: 30rpx; font-weight: 500;
		border-radius: 16rpx; border: none;
	}
	.popup-btn::after { border: none; }
</style>
