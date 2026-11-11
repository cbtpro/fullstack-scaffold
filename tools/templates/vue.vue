<script setup>
import { ref } from 'vue';
import { loadRecords, requiresToken } from './records.js';

const token = ref('');
const result = ref(null);
const error = ref('');
const busy = ref(false);

async function load(page) {
  busy.value = true;
  error.value = '';
  try {
    result.value = await loadRecords(page, token.value);
  } catch (failure) {
    result.value = null;
    error.value = failure.message;
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <main>
    <h1>示例记录</h1>
    <label v-if="requiresToken">
      访问令牌 <input v-model="token" type="password" autocomplete="off" />
    </label>
    <button :disabled="busy" @click="load(1)">查询</button>
    <p v-if="error" role="alert">{{ error }}</p>
    <template v-if="result">
      <ul><li v-for="item in result.list" :key="item.id">{{ item.name }} · {{ item.id }}</li></ul>
      <button :disabled="busy || result.pageNum <= 1" @click="load(result.pageNum - 1)">上一页</button>
      <button :disabled="busy || result.pageNum * result.pageSize >= result.total" @click="load(result.pageNum + 1)">下一页</button>
    </template>
  </main>
</template>
