<!-- mango-page-baseline-exception list: 个人中心每日上岗日志按单日返回完整记录，无分页接口和搜索枚举，仅按日期刷新。 -->
<template>
  <MangoListPage class="personal-attendance-page" data-page="system.personal-attendance">
    <MangoPageSection>
      <el-card shadow="never" class="personal-attendance-card">
        <div class="personal-attendance-card__header">
          <div>
            <div class="personal-attendance-card__title">我的出勤</div>
            <div class="personal-attendance-card__desc">自助上岗、下岗，并查看每日出勤区间记录（未维护记录的日期默认按正常上班）</div>
          </div>
          <div class="personal-attendance-card__status" data-field="personal.attendance.current">
            <span>当前状态：</span>
            <el-tag :type="statusTagType(currentStatus)" effect="light">
              {{ currentStatusLabel }}
            </el-tag>
          </div>
        </div>
        <el-alert
          v-if="currentError"
          type="error"
          :closable="false"
          show-icon
          class="personal-attendance-card__alert"
          title="出勤状态加载失败，请重试"
        />
        <el-alert
          v-else-if="currentLoaded && !canSelfOperate"
          type="info"
          :closable="false"
          show-icon
          class="personal-attendance-card__alert"
          :title="`当前状态为${currentStatusLabel}，由管理员维护，暂不能自助上岗或下岗`"
        />
        <div class="personal-attendance-card__actions">
          <el-button
            type="primary"
            data-action="personal.attendance.clock-in"
            :loading="clockLoading === 'in'"
            :disabled="currentError || !canSelfOperate || currentStatus === 'ON_DUTY' || clockLoading !== ''"
            @click="clockIn"
          >
            上岗
          </el-button>
          <el-button
            type="warning"
            data-action="personal.attendance.clock-out"
            :loading="clockLoading === 'out'"
            :disabled="currentError || !canSelfOperate || currentStatus === 'OFF_DUTY' || clockLoading !== ''"
            @click="clockOut"
          >
            下岗
          </el-button>
        </div>
      </el-card>
    </MangoPageSection>

    <MangoListPanel>
      <template #view-actions>
        <div class="personal-attendance-page__toolbar">
          <el-date-picker
            v-model="dailyDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择日期"
            data-field="personal.attendance.date"
            @change="loadDaily"
          />
          <el-button :loading="dailyLoading" @click="loadDaily">刷新</el-button>
        </div>
      </template>

      <el-table
        v-loading="dailyLoading"
        :data="dailyItems"
        row-key="id"
        border
        stripe
        empty-text="当日暂无出勤记录"
        data-surface="personal.attendance.table"
      >
        <el-table-column prop="displayName" label="用户" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">{{ row.displayName || `用户 ${row.userId}` }}</template>
        </el-table-column>
        <el-table-column prop="attendanceStatus" label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.attendanceStatus)" effect="light">
              {{ row.attendanceStatusLabel || row.attendanceStatus }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="开始时间" width="170">
          <template #default="{ row }">{{ formatTime(row.effectiveFrom) }}</template>
        </el-table-column>
        <el-table-column label="结束时间" width="170">
          <template #default="{ row }">{{ row.ongoing ? '进行中' : formatTime(row.effectiveTo) }}</template>
        </el-table-column>
        <el-table-column label="时长" width="130">
          <template #default="{ row }">{{ durationLabel(row.durationMinutes) }}</template>
        </el-table-column>
        <el-table-column prop="onDuty" label="在岗" width="90">
          <template #default="{ row }">
            <el-tag :type="row.onDuty ? 'success' : 'info'" effect="plain">
              {{ row.onDuty ? '在岗' : '不在岗' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </MangoListPanel>
  </MangoListPage>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { MangoListPage, MangoListPanel, MangoPageSection } from '@mango/common';
import {
  attendanceApi,
  type UserAttendanceDailyItemVO,
  type UserAttendanceStatus,
  type UserAttendanceVO,
} from '@mango/rbac';

defineOptions({ name: 'PersonalAttendanceView' });

const current = ref<UserAttendanceVO | null>(null);
const currentLoaded = ref(false);
const currentError = ref(false);
const dailyDate = ref(today());
const dailyItems = ref<UserAttendanceDailyItemVO[]>([]);
const clockLoading = ref<'' | 'in' | 'out'>('');
const dailyLoading = ref(false);

const currentStatus = computed<UserAttendanceStatus | undefined>(() => current.value?.attendanceStatus);
const currentStatusLabel = computed(() => {
  if (currentError.value) return '状态未知';
  if (!currentLoaded.value) return '加载中';
  return current.value?.attendanceStatusLabel || statusLabel(currentStatus.value);
});
const canSelfOperate = computed(() => currentStatus.value === 'ON_DUTY' || currentStatus.value === 'OFF_DUTY');

function today() {
  const now = new Date();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${now.getFullYear()}-${month}-${day}`;
}

function statusLabel(status?: string) {
  const labels: Record<string, string> = {
    ON_DUTY: '正常上班',
    BUSINESS_TRIP: '出差',
    LEAVE: '请假',
    VACATION: '休假',
    OFF_DUTY: '不在岗',
  };
  return status ? labels[status] || status : '-';
}

function statusTagType(status?: string) {
  if (status === 'ON_DUTY' || status === 'BUSINESS_TRIP') return 'success';
  if (status === 'LEAVE' || status === 'VACATION') return 'warning';
  return 'info';
}

function formatTime(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 16) : '-';
}

function durationLabel(minutes?: number) {
  const total = Math.max(0, minutes ?? 0);
  const hours = Math.floor(total / 60);
  const rest = total % 60;
  if (hours === 0) return `${rest} 分钟`;
  return rest === 0 ? `${hours} 小时` : `${hours} 小时 ${rest} 分钟`;
}

async function loadCurrent() {
  currentError.value = false;
  try {
    current.value = await attendanceApi.myCurrent();
  } catch {
    current.value = null;
    currentError.value = true;
    ElMessage.error('出勤状态加载失败，请重试');
  } finally {
    currentLoaded.value = true;
  }
}

async function loadDaily() {
  dailyLoading.value = true;
  try {
    const result = await attendanceApi.myDaily(dailyDate.value);
    dailyItems.value = result?.items ?? [];
  } catch {
    dailyItems.value = [];
    ElMessage.error('每日出勤记录加载失败，请重试');
  } finally {
    dailyLoading.value = false;
  }
}

async function clockIn() {
  clockLoading.value = 'in';
  try {
    current.value = await attendanceApi.clockIn();
    ElMessage.success('上岗成功');
    await loadDaily();
  } catch {
    ElMessage.error('上岗失败，请稍后重试');
  } finally {
    clockLoading.value = '';
  }
}

async function clockOut() {
  clockLoading.value = 'out';
  try {
    current.value = await attendanceApi.clockOut();
    ElMessage.success('下岗成功');
    await loadDaily();
  } catch {
    ElMessage.error('下岗失败，请稍后重试');
  } finally {
    clockLoading.value = '';
  }
}

onMounted(() => {
  void loadCurrent();
  void loadDaily();
});
</script>

<style scoped>
.personal-attendance-page {
  min-width: 0;
}

.personal-attendance-card {
  margin-bottom: 16px;
}

.personal-attendance-card__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.personal-attendance-card__title {
  font-size: 16px;
  font-weight: 600;
}

.personal-attendance-card__desc {
  margin-top: 4px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.personal-attendance-card__status {
  display: flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
}

.personal-attendance-card__alert {
  margin-top: 12px;
}

.personal-attendance-card__actions {
  margin-top: 16px;
  display: flex;
  gap: 12px;
}

.personal-attendance-page__toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
