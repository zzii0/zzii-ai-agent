<template>
  <div class="register-container">
    <div class="register-box">
      <div class="register-header">
        <h1 class="title">zziiAI 智能体平台</h1>
        <p class="subtitle">创建新账户</p>
      </div>

      <div class="form-container">
        <div class="form-group">
          <label>用户名</label>
          <input
              v-model="form.username"
              type="text"
              placeholder="3-20个字符"
              @keyup.enter="handleRegister"
          />
        </div>
        <div class="form-group">
          <label>密码</label>
          <input
              v-model="form.password"
              type="password"
              placeholder="至少6个字符"
              @keyup.enter="handleRegister"
          />
        </div>
        <div class="form-group">
          <label>邮箱（可选）</label>
          <input
              v-model="form.email"
              type="email"
              placeholder="请输入邮箱"
              @keyup.enter="handleRegister"
          />
        </div>
        <button class="submit-btn" @click="handleRegister" :disabled="loading">
          {{ loading ? '注册中...' : '注册' }}
        </button>
        <div class="extra-links">
          <span>已有账号？<router-link to="/login">去登录</router-link></span>
        </div>
        <div v-if="errorMessage" class="error-message">{{ errorMessage }}</div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { register } from '../api'

const router = useRouter()
const loading = ref(false)
const errorMessage = ref('')

const form = ref({
  username: '',
  password: '',
  email: ''
})

const handleRegister = async () => {
  if (!form.value.username || !form.value.password) {
    errorMessage.value = '请输入用户名和密码'
    return
  }
  if (form.value.username.length < 3 || form.value.username.length > 20) {
    errorMessage.value = '用户名长度必须在3-20个字符之间'
    return
  }
  if (form.value.password.length < 6) {
    errorMessage.value = '密码长度不能少于6个字符'
    return
  }

  loading.value = true
  errorMessage.value = ''

  try {
    await register(
        form.value.username,
        form.value.password,
        form.value.email
    )
    // 注册成功，跳转到登录页并携带成功标记
    router.push('/login?registered=true')
  } catch (error) {
    errorMessage.value = error.response?.data?.message || '注册失败，请重试'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.register-container {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
}

.register-box {
  background: white;
  border-radius: 12px;
  box-shadow: 0 10px 40px rgba(0, 0, 0, 0.2);
  padding: 40px;
  width: 100%;
  max-width: 420px;
}

.register-header {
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
  .register-box {
    padding: 30px 20px;
    margin: 20px;
  }
  .title {
    font-size: 24px;
  }
}
</style>