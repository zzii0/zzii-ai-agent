<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'

const router = useRouter()
const route = useRoute()
const username = ref('')

// 判断是否为登录/注册页
const isAuthPage = computed(() => {
  return route.path === '/login' || route.path === '/register'
})

// 从 localStorage 更新用户名
const updateUsername = () => {
  username.value = localStorage.getItem('username') || ''
}

// 登出
const handleLogout = () => {
  localStorage.removeItem('token')
  localStorage.removeItem('username')
  username.value = ''
  router.push('/login')
}

// 监听路由变化，自动更新用户名（含首次加载）
watch(
    () => route.path,
    () => {
      updateUsername()
    },
    { immediate: true }
)

// 可选：监听其他标签页的 localStorage 变化
onMounted(() => {
  window.addEventListener('storage', (e) => {
    if (e.key === 'username') {
      updateUsername()
    }
  })
})
</script>

<template>
  <div>
    <!-- 只在已登录且非登录/注册页显示用户栏 -->
    <div v-if="username && !isAuthPage" class="user-info-bar">
      <span class="welcome-text">欢迎，{{ username }}</span>
      <button class="logout-btn" @click="handleLogout">退出登录</button>
    </div>
    <router-view />
  </div>
</template>

<style>
* {
  box-sizing: border-box;
  margin: 0;
  padding: 0;
}

html, body {
  font-family: 'PingFang SC', 'Microsoft YaHei', 'Helvetica Neue', Helvetica, Arial, sans-serif;
  font-size: 16px;
  color: #333;
  background-color: #f0f2f5;
  width: 100%;
  height: 100%;
  overflow-x: hidden;
}

#app {
  width: 100%;
  height: 100%;
}

a {
  text-decoration: none;
  color: inherit;
}

button {
  cursor: pointer;
}

.user-info-bar {
  position: fixed;
  top: 0;
  right: 0;
  padding: 10px 20px;
  background: rgba(255, 255, 255, 0.95);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
  display: flex;
  align-items: center;
  gap: 15px;
  z-index: 1000;
  border-radius: 0 0 0 8px;
}

.welcome-text {
  font-size: 14px;
  color: #666;
}

.logout-btn {
  padding: 6px 12px;
  background: #ff4d4f;
  color: white;
  border: none;
  border-radius: 4px;
  font-size: 14px;
  transition: background 0.3s;
}

.logout-btn:hover {
  background: #ff7875;
}

/* 响应式字体大小 */
@media (max-width: 768px) {
  html, body {
    font-size: 15px;
  }

  .user-info-bar {
    padding: 8px 12px;
  }

  .welcome-text {
    font-size: 12px;
  }

  .logout-btn {
    font-size: 12px;
    padding: 4px 8px;
  }
}

@media (max-width: 480px) {
  html, body {
    font-size: 14px;
  }
}

/* 滚动条样式 */
::-webkit-scrollbar {
  width: 6px;
  height: 6px;
}

::-webkit-scrollbar-track {
  background: #f1f1f1;
  border-radius: 3px;
}

::-webkit-scrollbar-thumb {
  background: #ccc;
  border-radius: 3px;
}

::-webkit-scrollbar-thumb:hover {
  background: #aaa;
}
</style>
