import { http } from './index'

/** 用户自己的 LLM 配置；API Key 只提交、不回显明文 */
export const getLlmConfig = () => http.get('/settings/llm')
export const saveLlmConfig = data => http.put('/settings/llm', data)
export const clearLlmConfig = () => http.delete('/settings/llm')
/** 测试连接可能等模型响应，单独放宽超时 */
export const testLlmConfig = data => http.post('/settings/llm/test', data, { timeout: 100000 })

/** 用户自己的 embedding 配置（可选）；未配置时画像匹配退回字符相似度 */
export const getEmbeddingConfig = () => http.get('/settings/embedding')
export const saveEmbeddingConfig = data => http.put('/settings/embedding', data)
export const clearEmbeddingConfig = () => http.delete('/settings/embedding')
export const testEmbeddingConfig = data => http.post('/settings/embedding/test', data, { timeout: 60000 })
