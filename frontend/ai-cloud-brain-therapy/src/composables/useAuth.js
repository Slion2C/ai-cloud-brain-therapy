import { ref } from 'vue'

const isLoggedIn = ref(true) // mock
const currentUser = ref({
  name: '王小明',
  cardNo: '202405150023',
  avatar: '王',
  phone: '138****5678',
  gender: '男',
  age: 32,
  bloodType: 'A 型',
  allergies: '青霉素过敏',
  createdDate: '2024-05-15'
})

export function useAuth() {
  function login(credentials) {
    // mock login
    isLoggedIn.value = true
  }

  function logout() {
    isLoggedIn.value = false
  }

  return {
    isLoggedIn,
    currentUser,
    login,
    logout
  }
}
