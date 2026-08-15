<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { ontologyApi, type CreateOntologyRequest } from '@/api/ontology'

const router = useRouter()
const formRef = ref<FormInstance>()
const submitting = ref(false)
const form = reactive<CreateOntologyRequest>({
  code: 'payment_finance',
  name: '支付收入与利润分析',
  domainCode: 'payment_finance',
  description: '用于收入、渠道成本、毛利、预算执行与滚动预测。',
  ownerOrgId: '',
  ownerUserId: '',
  templateCode: '',
})
const rules: FormRules<CreateOntologyRequest> = {
  code: [{required: true}, {pattern: /^[a-z][a-z0-9_]{2,127}$/, message: '请输入小写字母、数字或下划线'}],
  name: [{required: true, message: '请输入名称'}],
  ownerOrgId: [{required: true, message: '请输入负责组织'}],
  ownerUserId: [{required: true, message: '请输入负责人'}],
}

async function submit() {
  if (!await formRef.value?.validate().catch(() => false)) return
  submitting.value = true
  try {
    const ontology = await ontologyApi.create(form)
    ElMessage.success('本体草稿已创建')
    await router.replace(`/ontologies/${ontology.id}/model`)
  } catch {
    ElMessage.error('创建失败，请检查编码是否重复')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <main class="page-shell narrow">
    <div class="page-header compact">
      <div>
        <p class="eyebrow">新建本体</p>
        <h1>创建本体</h1>
        <p class="subtitle">可选择模板快速开始，也可以创建空白本体后自行建模。</p>
      </div>
    </div>
    <el-card shadow="never">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="模板">
          <el-select v-model="form.templateCode" placeholder="不使用模板（空白本体）" clearable style="width: 100%">
            <el-option label="空白本体（不使用模板）" value="" />
            <el-option label="支付收入与利润分析" value="payment_profit_analysis" />
            <el-option label="营销增长本体" value="marketing_campaign" />
            <el-option label="企业全域营销本体" value="marketing_enterprise" />
          </el-select>
        </el-form-item>
        <div class="form-grid">
          <el-form-item label="本体名称" prop="name"><el-input v-model="form.name" /></el-form-item>
          <el-form-item label="稳定编码" prop="code"><el-input v-model="form.code" /></el-form-item>
          <el-form-item label="负责组织" prop="ownerOrgId"><el-input v-model="form.ownerOrgId" /></el-form-item>
          <el-form-item label="负责人" prop="ownerUserId"><el-input v-model="form.ownerUserId" /></el-form-item>
        </div>
        <el-form-item label="业务说明" prop="description"><el-input v-model="form.description" type="textarea" :rows="4" /></el-form-item>
        <div class="form-actions">
          <el-button @click="router.back()">取消</el-button>
          <el-button type="primary" :loading="submitting" @click="submit">创建并进入建模</el-button>
        </div>
      </el-form>
    </el-card>
  </main>
</template>
