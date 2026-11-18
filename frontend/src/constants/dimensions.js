export const DIM_NAME = {
  tech: '技术点覆盖',
  logic: '逻辑顺序',
  depth: '深度',
  expression: '表达'
}

export const DIM_KEYS = ['tech', 'logic', 'depth', 'expression']

export function dimName(key) {
  return DIM_NAME[key] || key
}
