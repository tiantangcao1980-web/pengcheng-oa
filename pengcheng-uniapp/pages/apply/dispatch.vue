<template>
	<view class="page">
		<scroll-view scroll-y class="form-scroll">
			<view class="form-section">
				<view class="form-item">
					<text class="form-label">用车开始时间 <text class="required">*</text></text>
					<picker mode="datetime" @change="e => form.useTimeStart = e.detail.value">
						<view class="picker-value">
							<text :class="{ placeholder: !form.useTimeStart }">{{ form.useTimeStart || '请选择用车开始时间' }}</text>
							<u-icon name="arrow-right" color="#CCC" size="14"></u-icon>
						</view>
					</picker>
				</view>
				<view class="form-item">
					<text class="form-label">用车结束时间 <text class="required">*</text></text>
					<picker mode="datetime" @change="e => form.useTimeEnd = e.detail.value">
						<view class="picker-value">
							<text :class="{ placeholder: !form.useTimeEnd }">{{ form.useTimeEnd || '请选择用车结束时间' }}</text>
							<u-icon name="arrow-right" color="#CCC" size="14"></u-icon>
						</view>
					</picker>
				</view>
				<view class="form-item">
					<text class="form-label">起点 <text class="required">*</text></text>
					<input class="form-input" v-model="form.startLocation" placeholder="请输入起点" maxlength="80" />
				</view>
				<view class="form-item">
					<text class="form-label">终点 <text class="required">*</text></text>
					<input class="form-input" v-model="form.endLocation" placeholder="请输入终点" maxlength="80" />
				</view>
				<view class="form-item">
					<text class="form-label">客户姓名</text>
					<input class="form-input" v-model="form.customerName" placeholder="客户姓氏即可" maxlength="20" />
				</view>
				<view class="form-item">
					<text class="form-label">客户手机号</text>
					<input class="form-input" v-model="form.customerPhone" type="number" maxlength="11" placeholder="请输入客户手机号" />
				</view>
				<view class="form-item">
					<text class="form-label">乘车人数 <text class="required">*</text></text>
					<input class="form-input" v-model="form.customerCount" type="number" maxlength="3" placeholder="默认 1" />
				</view>
				<view class="form-item">
					<text class="form-label">用车事由 <text class="required">*</text></text>
					<picker :range="purposeList" range-key="label" @change="onPurposeChange">
						<view class="picker-value">
							<text :class="{ placeholder: !form.purposeLabel }">{{ form.purposeLabel || '请选择用车事由' }}</text>
							<u-icon name="arrow-right" color="#CCC" size="14"></u-icon>
						</view>
					</picker>
				</view>
				<view class="form-item">
					<text class="form-label">备注</text>
					<textarea class="form-textarea" v-model="form.remark" placeholder="请输入备注（500 字以内）" maxlength="500"></textarea>
				</view>
			</view>
		</scroll-view>
		<view class="btn-wrap">
			<button class="submit-btn" :disabled="submitting" @tap="handleSubmit">
				{{ submitting ? '提交中...' : '提交申请' }}
			</button>
		</view>
	</view>
</template>

<script>
	import { applyDispatch } from '../../utils/api.js'

	export default {
		data() {
			return {
				form: {
					useTimeStart: '',
					useTimeEnd: '',
					startLocation: '',
					endLocation: '',
					customerName: '',
					customerPhone: '',
					customerCount: '1',
					purpose: '',
					purposeLabel: '',
					remark: ''
				},
				purposeList: [
					{ label: '带看', value: '带看' },
					{ label: '接机', value: '接机' },
					{ label: '送站', value: '送站' },
					{ label: '其他', value: '其他' }
				],
				submitting: false
			}
		},
		methods: {
			onPurposeChange(e) {
				const item = this.purposeList[e.detail.value]
				if (!item) return
				this.form.purpose = item.value
				this.form.purposeLabel = item.label
			},
			validatePhone(phone) {
				if (!phone) return true
				return /^1[3-9]\d{9}$/.test(phone)
			},
			async handleSubmit() {
				if (!this.form.useTimeStart) return uni.showToast({ title: '请选择用车开始时间', icon: 'none' })
				if (!this.form.useTimeEnd) return uni.showToast({ title: '请选择用车结束时间', icon: 'none' })
				const startMs = new Date(this.form.useTimeStart.replace(' ', 'T')).getTime()
				const endMs = new Date(this.form.useTimeEnd.replace(' ', 'T')).getTime()
				if (!isNaN(startMs) && !isNaN(endMs) && endMs <= startMs) {
					return uni.showToast({ title: '结束时间必须晚于开始时间', icon: 'none' })
				}
				if (!this.form.startLocation.trim()) return uni.showToast({ title: '请输入起点', icon: 'none' })
				if (!this.form.endLocation.trim()) return uni.showToast({ title: '请输入终点', icon: 'none' })
				if (!this.validatePhone(this.form.customerPhone)) {
					return uni.showToast({ title: '客户手机号格式不正确', icon: 'none' })
				}
				const count = parseInt(this.form.customerCount, 10)
				if (!count || count < 1) return uni.showToast({ title: '乘车人数至少为 1', icon: 'none' })
				if (!this.form.purpose) return uni.showToast({ title: '请选择用车事由', icon: 'none' })

				this.submitting = true
				try {
					await applyDispatch({
						useTimeStart: this.form.useTimeStart.replace(' ', 'T'),
						useTimeEnd: this.form.useTimeEnd.replace(' ', 'T'),
						startLocation: this.form.startLocation.trim(),
						endLocation: this.form.endLocation.trim(),
						customerName: this.form.customerName.trim(),
						customerPhone: this.form.customerPhone.trim(),
						customerCount: count,
						purpose: this.form.purpose,
						remark: this.form.remark?.trim() || ''
					})
					uni.showToast({ title: '提交成功', icon: 'success' })
					setTimeout(() => uni.navigateBack(), 1200)
				} catch (err) { console.error(err) }
				finally { this.submitting = false }
			}
		}
	}
</script>

<style lang="scss" scoped>
	.page { min-height: 100vh; min-height: 100dvh; background: #F0F0F0; display: flex; flex-direction: column; }
	.form-scroll { flex: 1; }
	.form-section { margin: 20rpx; background: #FFF; border-radius: 16rpx; padding: 8rpx 24rpx; }
	.form-item { padding: 24rpx 0; border-bottom: 1rpx solid #F5F5F5; &:last-child { border-bottom: none; } }
	.form-label { font-size: 26rpx; color: #666; margin-bottom: 12rpx; display: block; }
	.required { color: #F5222D; }
	.form-input {
		height: 72rpx; font-size: 28rpx; color: #1A1A1A;
		border: 1rpx solid #E8E8E8; border-radius: 8rpx; padding: 0 16rpx;
	}
	.picker-value {
		height: 72rpx; display: flex; align-items: center; justify-content: space-between;
		border: 1rpx solid #E8E8E8; border-radius: 8rpx; padding: 0 16rpx;
		font-size: 28rpx; color: #1A1A1A;
	}
	.placeholder { color: #C0C0C0; }
	.form-textarea {
		width: 100%; min-height: 160rpx; font-size: 28rpx; color: #1A1A1A;
		border: 1rpx solid #E8E8E8; border-radius: 8rpx; padding: 16rpx; box-sizing: border-box;
	}
	.btn-wrap { padding: 20rpx 24rpx 40rpx; background: #FFF; }
	.submit-btn {
		height: 88rpx; line-height: 88rpx; background: #07C160; color: #FFF;
		font-size: 30rpx; font-weight: 500; border-radius: 16rpx; border: none;
		&[disabled] { opacity: 0.6; }
	}
	.submit-btn::after { border: none; }
</style>
