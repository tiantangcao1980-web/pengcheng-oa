<template>
	<view class="page">
		<!-- 签到前：扫码提示 -->
		<view class="scan-section" v-if="!signResult">
			<view class="scan-icon-wrap">
				<u-icon name="scan" color="#07C160" size="64"></u-icon>
			</view>
			<text class="scan-title">扫码签到</text>
			<text class="scan-desc">请扫描项目现场二维码进行签到</text>
			<button class="scan-btn" @tap="handleScan">
				<u-icon name="scan" color="#FFF" size="18"></u-icon>
				<text class="scan-btn-text">打开扫码</text>
			</button>
		</view>

		<!-- 签到成功结果 -->
		<view class="result-section" v-else>
			<view class="result-card">
				<view class="result-icon">
					<u-icon name="checkmark-circle" color="#07C160" size="48"></u-icon>
				</view>
				<text class="result-title">签到成功</text>
				<view class="result-info">
					<view class="result-row">
						<text class="result-label">项目名称</text>
						<text class="result-value">{{ signResult.projectName || '--' }}</text>
					</view>
					<view class="result-row">
						<text class="result-label">签到时间</text>
						<text class="result-value">{{ formatSignTime(signResult.signTime) }}</text>
					</view>
					<view class="result-row">
						<text class="result-label">位置描述</text>
						<text class="result-value">{{ signResult.locationDesc || '--' }}</text>
					</view>
				</view>
				<!-- 签到照片缩略图 -->
				<view class="sign-photo-row" v-if="signedPhotoUrl">
					<text class="sign-photo-label">签到照片</text>
					<image class="sign-photo-thumb" :src="signedPhotoUrl" mode="aspectFill"
						@tap="previewSignedPhoto" />
				</view>
			</view>
			<button class="again-btn" @tap="resetSign">重新签到</button>
		</view>
	</view>
</template>

<script>
	import { signAttendance, uploadFile } from '../../utils/api.js'
	import { createOrphanPhotoTracker, extractUploadedUrl } from '../../utils/photo-orphan.js'

	// 页面级孤儿照片追踪器（拍照已上传 / 业务接口未提交的 photoUrl）
	const orphanPhoto = createOrphanPhotoTracker()

	export default {
		data() {
			return {
				signResult: null,
				signedPhotoUrl: '',
				pendingProjectCode: ''
			}
		},
		onUnload() {
			orphanPhoto.clear()
		},
		methods: {
			handleScan() {
				uni.scanCode({
					scanType: ['qrCode'],
					success: (scanRes) => {
						const projectCode = scanRes.result
						if (!projectCode) {
							return uni.showToast({ title: '无效的签到二维码', icon: 'none' })
						}
						this.pendingProjectCode = projectCode
						// 扫码成功后弹窗询问是否拍照（与 clock.vue 拍照打卡对称）
						uni.showModal({
							title: '拍照签到',
							content: '是否需要拍照记录签到？',
							confirmText: '拍照签到',
							cancelText: '跳过拍照',
							success: (res) => {
								if (res.confirm) {
									this.takePhotoAndSign(projectCode)
								} else if (res.cancel) {
									this.doSign(projectCode)
								}
							}
						})
					},
					fail: () => {
						uni.showToast({ title: '扫码取消', icon: 'none' })
					}
				})
			},
			async takePhotoAndSign(projectCode) {
				// 重拍/重新上传前，先清掉上一次的孤儿照片
				await orphanPhoto.clear()
				let chooseRes
				try {
					chooseRes = await new Promise((resolve, reject) => {
						uni.chooseImage({
							count: 1,
							sizeType: ['compressed'],
							sourceType: ['camera'],
							success: resolve,
							fail: reject
						})
					})
				} catch (err) {
					uni.showToast({ title: '拍照取消', icon: 'none' })
					return
				}
				const filePath = chooseRes.tempFilePaths[0]
				// 两步上传：先调 /api/sys/file/upload 拿到 photoUrl，再随签到一起提交
				uni.showLoading({ title: '上传中...' })
				let photoUrl = ''
				try {
					const uploadRes = await uploadFile(filePath)
					photoUrl = extractUploadedUrl(uploadRes)
					orphanPhoto.set(photoUrl)
				} catch (err) {
					uni.hideLoading()
					uni.showModal({
						title: '提示',
						content: '照片上传失败，是否仍要签到？',
						success: (modalRes) => {
							if (modalRes.confirm) {
								this.doSign(projectCode)
							}
						}
					})
					return
				}
				uni.hideLoading()
				await this.doSign(projectCode, photoUrl)
			},
			async doSign(projectCode, photoUrl) {
				uni.showLoading({ title: '签到中...' })
				try {
					const locRes = await new Promise((resolve, reject) => {
						uni.getLocation({
							type: 'gcj02',
							success: resolve,
							fail: () => reject(new Error('获取定位失败，请开启定位权限'))
						})
					})
					const payload = {
						projectCode,
						latitude: locRes.latitude,
						longitude: locRes.longitude
					}
					if (photoUrl) {
						payload.photoUrl = photoUrl
					}
					const res = await signAttendance(payload)
					this.signResult = res.data || { projectName: projectCode, signTime: new Date().toISOString(), locationDesc: '' }
					this.signedPhotoUrl = photoUrl || ''
					// 已成功落库的 photoUrl 不再是孤儿
					orphanPhoto.consume()
				} catch (err) {
					const msg = err.message || '签到失败'
					if (err.code === 400 || msg.includes('无效') || msg.includes('not found')) {
						uni.showToast({ title: '无效的签到二维码', icon: 'none' })
					} else {
						uni.showToast({ title: msg, icon: 'none' })
					}
				} finally {
					uni.hideLoading()
				}
			},
			formatSignTime(value) {
				if (!value) return '--'
				return String(value).replace('T', ' ').slice(0, 19)
			},
			previewSignedPhoto() {
				if (!this.signedPhotoUrl) return
				uni.previewImage({ urls: [this.signedPhotoUrl] })
			},
			resetSign() {
				this.signResult = null
				this.signedPhotoUrl = ''
				this.pendingProjectCode = ''
			}
		}
	}
</script>

<style lang="scss" scoped>
	.page { min-height: 100vh; min-height: 100dvh; background: #F0F0F0; }
	.scan-section {
		display: flex; flex-direction: column; align-items: center;
		padding: 120rpx 40rpx;
	}
	.scan-icon-wrap {
		width: 160rpx; height: 160rpx; border-radius: 50%;
		background: rgba(7,193,96,0.1); display: flex; align-items: center; justify-content: center;
		margin-bottom: 32rpx;
	}
	.scan-title { font-size: 36rpx; font-weight: 600; color: #1A1A1A; margin-bottom: 12rpx; }
	.scan-desc { font-size: 26rpx; color: #999; margin-bottom: 48rpx; }
	.scan-btn {
		display: flex; align-items: center; justify-content: center; gap: 12rpx;
		width: 360rpx; height: 88rpx; background: #07C160; border-radius: 44rpx; border: none;
	}
	.scan-btn-text { font-size: 30rpx; color: #FFF; font-weight: 500; }
	.scan-btn::after { border: none; }

	.result-section { padding: 60rpx 20rpx; }
	.result-card {
		background: #FFF; border-radius: 16rpx; padding: 40rpx 24rpx; text-align: center;
	}
	.result-icon { margin-bottom: 16rpx; }
	.result-title { font-size: 36rpx; font-weight: 600; color: #07C160; margin-bottom: 32rpx; display: block; }
	.result-info { text-align: left; }
	.result-row {
		display: flex; justify-content: space-between; padding: 16rpx 0;
		border-bottom: 1rpx solid #F5F5F5;
		&:last-child { border-bottom: none; }
	}
	.result-label { font-size: 26rpx; color: #999; }
	.result-value { font-size: 26rpx; color: #333; }
	.sign-photo-row {
		display: flex; align-items: center; gap: 16rpx;
		margin-top: 24rpx; padding-top: 24rpx;
		border-top: 1rpx solid #F0F0F0;
	}
	.sign-photo-label { font-size: 24rpx; color: #999; flex: 1; }
	.sign-photo-thumb {
		width: 120rpx; height: 120rpx; border-radius: 16rpx; background: #F5F5F5;
	}
	.again-btn {
		margin-top: 32rpx; height: 88rpx; line-height: 88rpx;
		background: #FFF; color: #07C160; font-size: 30rpx; font-weight: 500;
		border-radius: 16rpx; border: none;
	}
	.again-btn::after { border: none; }
</style>
