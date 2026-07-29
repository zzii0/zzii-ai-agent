import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/Login.vue'),
    meta: { title: '登录 - zziiAI超级智能体应用平台', requiresAuth: false }
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('../views/Register.vue'),
    meta: { title: '注册 - zziiAI超级智能体应用平台', requiresAuth: false }
  },
  {
    path: '/',
    name: 'Home',
    component: () => import('../views/Home.vue'),
    meta: { title: '首页 - zziiAI超级智能体应用平台', requiresAuth: true }
  },
  {
    path: '/love-master',
    name: 'LoveMaster',
    component: () => import('../views/LoveMaster.vue'),
    meta: { title: 'AI恋爱大师 - zziiAI超级智能体应用平台', requiresAuth: true }
  },
  {
    path: '/super-agent',
    name: 'SuperAgent',
    component: () => import('../views/SuperAgent.vue'),
    meta: { title: 'AI超级智能体 - zziiAI超级智能体应用平台', requiresAuth: true }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 解析 JWT Token，检查是否过期
const isTokenExpired = (token) => {
  if (!token) return true
  try {
    const payload = JSON.parse(atob(token.split('.')[1]))
    // exp 是秒级时间戳，Date.now() 是毫秒级
    return payload.exp * 1000 < Date.now()
  } catch (e) {
    return true
  }
}

router.beforeEach((to, from, next) => {
  if (to.meta.title) {
    document.title = to.meta.title
  }

  const requiresAuth = to.meta.requiresAuth !== false
  const token = localStorage.getItem('token')

  if (requiresAuth && (!token || isTokenExpired(token))) {
    // token 不存在或已过期，清除并跳转登录
    localStorage.removeItem('token')
    localStorage.removeItem('username')
    next('/login')
  } else if ((to.path === '/login' || to.path === '/register') && token && !isTokenExpired(token)) {
    // 已登录且 token 有效，访问登录/注册页时重定向到首页
    next('/')
  } else {
    next()
  }
})

export default router
