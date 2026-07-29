<template>
  <div class="login-container">
    <div class="login-box">
      <div class="login-header">
        <h1 class="title">zziiAI 智能体平台</h1>
        <p class="subtitle">欢迎回来，请登录</p>
      </div>

      <div class="form-container">
        <div class="form-group">
          <label>用户名</label>
          <input
              v-model="form.username"
              type="text"
              placeholder="请输入用户名"
              @keyup.enter="handleLogin"
          />
        </div>
        <div class="form-group">
          <label>密码</label>
          <input
              v-model="form.password"
              type="password"
              placeholder="请输入密码"
              @keyup.enter="handleLogin"
          />
        </div>
        <button class="submit-btn" @click="handleLogin" :disabled="loading">
          {{ loading ? '登录中...' : '登录' }}
        </button>
        <div class="extra-links">
          <span>还没有账号？<router-link to="/register">立即注册</router-link></span>
        </div>
        <div v-if="successMessage" class="success-message">{{ successMessage }}</div>
        <div v-if="errorMessage" class="error-message">{{ errorMessage }}</div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { login } from '../api'

const router = useRouter()
const route = useRoute()
const loading = ref(false)
const errorMessage = ref('')
const successMessage = ref('')

const form = ref({
  username: '',
  password: ''
})

onMounted(() => {
  // 如果注册成功跳转过来，显示提示
  if (route.query.registered === 'true') {
    successMessage.value = '注册成功，请登录'
    // 清除 URL 参数
    router.replace('/login')
  }
})

const handleLogin = async () => {
  if (!form.value.username || !form.value.password) {
    errorMessage.value = '请输入用户名和密码'
    return
  }

  loading.value = true
  errorMessage.value = ''
  successMessage.value = ''

  try {
    const response = await login(form.value.username, form.value.password)
    const { token, username } = response.data.data

    localStorage.setItem('token', token)
    localStorage.setItem('username', username)

    router.push('/')
  } catch (error) {
    errorMessage.value = error.response?.data?.message || '登录失败，请重试'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-container {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
}

.login-box {
  background: white;
  border-radius: 12px;
  box-shadow: 0 10px 40px rgba(0, 0, 0, 0.2);
  padding: 40px;
  width: 100%;
  max-width: 420px;
}

.login-header {
  text-align: center;
  margin-bottom: 30px;
}

.title {
  font-size: 28px;
  color: #333;
  margin: 0 0 10px 0;
  font-weight: bold;
}

.subtitle {
  font-size: 14px;
  color: #666;
  margin: 0;
}

.form-group {
  margin-bottom: 20px;
}

.form-group label {
  display: block;
  margin-bottom: 8px;
  color: #333;
  font-weight: 500;
  font-size: 14px;
}

.form-group input {
  width: 100%;
  padding: 12px;
  border: 1px solid #ddd;
  border-radius: 6px;
  font-size: 14px;
  transition: border-color 0.3s;
}

.form-group input:focus {
  outline: none;
  border-color: #667eea;
}

.submit-btn {
  width: 100%;
  padding: 14px;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  color: white;
  border: none;
  border-radius: 6px;
  font-size: 16px;
  font-weight: 500;
  cursor: pointer;
  transition: transform 0.2s, opacity 0.2s;
}

.submit-btn:hover:not(:disabled) {
  transform: translateY(-2px);
  box-shadow: 0 4px 12px rgba(102, 126, 234, 0.4);
}

.submit-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.extra-links {
  margin-top: 16px;
  text-align: center;
  font-size: 14px;
  color: #666;
}

.extra-links a {
  color: #667eea;
  text-decoration: none;
  font-weight: 500;
}
.extra-links a:hover {
  text-decoration: underline;
}

.success-message {
  margin-top: 16px;
  padding: 10px;
  background-color: #e6f7e6;
  color: #28a745;
  border-radius: 6px;
  text-align: center;
  font-size: 14px;
}

.error-message {
  margin-top: 16px;
  padding: 10px;
  background-color: #fee;
  color: #c33;
  border-radius: 6px;
  font-size: 14px;
  text-align: center;
}

@media (max-width: 480px) {
  .login-box {
    padding: 30px 20px;
    margin: 20px;
  }
  .title {
    font-size: 24px;
  }
}
</style>