<template>
  <div class="metric-scope-note">
    <el-tooltip placement="top" :show-after="200" effect="dark">
      <template #content>
        <div class="scope-tooltip">
          <p>· PV：页面被打开的次数，同一人多次访问重复计数</p>
          <p>· UV：按短链颁发的 uv Cookie 去重，有效期 30 天；换设备或清 Cookie 视为新访客</p>
          <p>· UIP：按来源 IP 去重，同一出口 IP 下的多台设备算 1 个</p>
          <p>· 跨日：以服务器时区（UTC+8）的 0 点为界</p>
          <p>· 按天趋势与今日快照中的 UV/UIP 为当日首次出现的访客/IP</p>
          <p>· 爬虫、监控探活、预加载等非真人访问无法识别，会一并计入</p>
        </div>
      </template>
      <span class="scope-trigger">
        <el-icon><InfoFilled /></el-icon>
        <span class="scope-text">口径：PV 为访问次数；UV 按浏览器 Cookie 去重（30 天内同一访客计 1 次）；UIP 按来源 IP 去重；按服务器时区（UTC+8）划分日期；爬虫与机器访问无法剔除。</span>
      </span>
    </el-tooltip>
  </div>
</template>

<script setup>
</script>

<style scoped>
.metric-scope-note {
  margin-top: 12px;
}
.scope-trigger {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
  color: #8a8f99;
  font-size: 12px;
  cursor: help;
}
.scope-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.scope-tooltip {
  max-width: 420px;
  font-size: 12px;
  line-height: 1.8;
}
.scope-tooltip p {
  margin: 0;
}
</style>
