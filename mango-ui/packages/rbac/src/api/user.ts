import { del, get, post, put } from '@mango/common/utils/request';
import type { ApiId } from '@mango/api-schema';

export interface UserQuery {
  pageNum?: number;
  pageSize?: number;
  username?: string;
  keyword?: string;
  nickname?: string;
  phone?: string;
  email?: string;
  status?: number;
  actorType?: string;
  partyType?: string;
  partyId?: ApiId;
  orgId?: ApiId;
  orgIds?: ApiId[];
  excludeOrgId?: ApiId;
}

export interface IdentityUserVO {
  userId?: ApiId;
  memberId?: ApiId;
  memberName?: string;
  memberType?: string;
  username: string;
  password?: string;
  nickname?: string;
  actorType?: string;
  partyType?: string;
  partyId?: ApiId;
  email?: string;
  phone?: string;
  avatar?: string;
  status?: number;
  memberStatus?: number;
  primaryOrgId?: ApiId;
  orgRelationId?: ApiId;
  orgId?: ApiId;
  postId?: ApiId;
  postName?: string;
  postCode?: string;
  primaryOrgFlag?: boolean;
  orgLeaderFlag?: boolean;
  tenantId?: string;
  lastLoginTime?: string;
  passwordResetRequired?: boolean;
  passwordUpdatedAt?: string;
  failedLoginCount?: number;
  lockedUntil?: string;
  lockedReason?: string;
  locked?: boolean;
  remark?: string;
  createTime?: string;
  updateTime?: string;
  roleNames?: string[];
  attendanceStatus?: UserAttendanceStatus;
  attendanceStatusLabel?: string;
}

export type UserAttendanceStatus = 'ON_DUTY' | 'BUSINESS_TRIP' | 'LEAVE' | 'VACATION' | 'OFF_DUTY';

export interface UserAttendanceVO {
  id?: ApiId;
  userId?: ApiId;
  attendanceStatus: UserAttendanceStatus;
  attendanceStatusLabel?: string;
  effectiveFrom?: string;
  effectiveTo?: string;
  remark?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface SaveUserAttendanceCommand {
  id?: ApiId;
  userId: ApiId;
  attendanceStatus: UserAttendanceStatus;
  effectiveFrom: string;
  effectiveTo?: string;
  remark?: string;
}

export interface UserAttendanceDailyItemVO {
  id?: ApiId;
  userId?: ApiId;
  displayName?: string;
  attendanceStatus: UserAttendanceStatus;
  attendanceStatusLabel?: string;
  effectiveFrom?: string;
  effectiveTo?: string;
  onDuty?: boolean;
  durationMinutes?: number;
  ongoing?: boolean;
}

export interface UserAttendanceDailyVO {
  date: string;
  items: UserAttendanceDailyItemVO[];
}

export interface IdentityAccountAvailabilityVO {
  status: 'AVAILABLE' | 'RECOVERABLE' | 'UNAVAILABLE';
  displayName?: string;
  maskedPhone?: string;
  maskedEmail?: string;
  memberNo?: string;
  removedAt?: string;
}

export interface PageResult<T> {
  list: T[];
  total: number;
  pageNum: number;
  pageSize: number;
}

export interface WecomUserSyncCommand {
  channelConfigId?: ApiId;
  corpId?: string;
  secret?: string;
  departmentId?: string;
  targetOrgId?: ApiId;
  targetOrgType?: number;
  fetchChild?: boolean;
  syncDepartments?: boolean;
  syncUsers?: boolean;
  skipUnchanged?: boolean;
  createMissingUsers?: boolean;
  updateMatchedUsers?: boolean;
}

export interface WecomUserSyncResult {
  totalCount: number;
  departmentTotalCount: number;
  departmentCreatedCount: number;
  departmentUpdatedCount: number;
  departmentSkippedCount: number;
  matchedCount: number;
  createdCount: number;
  updatedCount: number;
  boundIdentityCount: number;
  skippedCount: number;
  unchangedCount: number;
  failedCount: number;
  messages?: string[];
}

export interface ExternalIdentityBindingVO {
  id?: ApiId;
  userId?: ApiId;
  provider: string;
  corpId: string;
  externalUserId: string;
  displayName?: string;
  avatarFileId?: ApiId;
  bindSource?: string;
  bindStatus?: string;
  bindTime?: string;
  lastLoginTime?: string;
}

export interface BindExternalIdentityCommand {
  userId: ApiId;
  provider: string;
  corpId: string;
  externalUserId: string;
  displayName?: string;
  avatarFileId?: ApiId;
  replaceAvatarFile?: boolean;
  bindSource?: string;
}

type CreateUserCommand = Pick<
  IdentityUserVO,
  | 'username'
  | 'password'
  | 'nickname'
  | 'actorType'
  | 'partyType'
  | 'partyId'
  | 'email'
  | 'phone'
  | 'avatar'
  | 'status'
  | 'remark'
>;

type UpdateUserCommand = Pick<
  IdentityUserVO,
  'userId' | 'nickname' | 'partyType' | 'partyId' | 'email' | 'phone' | 'avatar' | 'status' | 'remark'
>;

interface BackendPageResult<T> {
  records?: T[];
  list?: T[];
  total?: number | string;
  current?: number | string;
  page?: number | string;
  size?: number | string;
  pageNum?: number | string;
  pageSize?: number | string;
}

export const attendanceApi = {
  currentBatch: (userIds: ApiId[]) => post<UserAttendanceVO[]>('/identity/user-attendances/current-batch', { userIds }),
  list: (userId: ApiId) => get<UserAttendanceVO[]>('/identity/user-attendances/list', { params: { userId } }),
  save: (data: SaveUserAttendanceCommand) => post<ApiId>('/identity/user-attendances/save', data),
  remove: (id: ApiId) => del<boolean>('/identity/user-attendances/delete', { params: { id } }),
  clockIn: () => post<UserAttendanceVO>('/identity/user-attendances/clock-in'),
  clockOut: () => post<UserAttendanceVO>('/identity/user-attendances/clock-out'),
  myCurrent: () => get<UserAttendanceVO | null>('/identity/user-attendances/my-current'),
  myDaily: (date: string) => get<UserAttendanceDailyVO>('/identity/user-attendances/my-daily', { params: { date } }),
  daily: (date: string) => get<UserAttendanceDailyVO>('/identity/user-attendances/daily', { params: { date } }),
};

export const userApi = {
  page(params?: UserQuery) {
    return get<BackendPageResult<IdentityUserVO>>('/identity/users/page', { params: toBackendQuery(params) }).then(
      (data) => toPageResult(data, params),
    );
  },
  detail: (userId: ApiId) => get<IdentityUserVO>('/identity/users/detail', { params: { userId } }),
  create: (data: IdentityUserVO) => post<ApiId>('/identity/users', toCreateCommand(data)),
  accountAvailability: (username: string) =>
    get<IdentityAccountAvailabilityVO>('/identity/users/account-availability', {
      params: { username },
    }),
  update: (data: IdentityUserVO) => put<boolean>('/identity/users', toUpdateCommand(data)),
  delete: (userId: ApiId) => del<boolean>('/identity/users', { params: { userId } }),
  deleteBatch: (userIds: ApiId[]) => post<number>('/identity/users/delete-batch', { userIds }),
  updateStatus: (userId: ApiId, status: number) => put<boolean>('/identity/users/status', { userId, status }),
  resetPassword: (userId: ApiId, password: string) =>
    put<boolean>('/identity/users/password/reset', { userId, password }),
  unlock: (userId: ApiId) => put<boolean>('/identity/users/unlock', { userId }),
  requirePasswordReset: (userId: ApiId) => put<boolean>('/identity/users/password/reset-required', { userId }),
  syncWecomUsers: (data: WecomUserSyncCommand) => post<WecomUserSyncResult>('/notice/wecom/users/sync', data),
  listExternalIdentities: (userId: ApiId) =>
    get<ExternalIdentityBindingVO[]>('/identity/users/external-identities', { params: { userId } }),
  bindExternalIdentity: (data: BindExternalIdentityCommand) =>
    post<ExternalIdentityBindingVO>('/identity/users/external-identities', data),
  unbindExternalIdentity: (data: { userId: ApiId; provider: string; corpId: string; externalUserId: string }) =>
    del<boolean>('/identity/users/external-identities', { data }),
};

function toBackendQuery(params?: UserQuery) {
  return {
    page: params?.pageNum,
    size: params?.pageSize,
    username: params?.username,
    keyword: params?.keyword,
    nickname: params?.nickname,
    phone: params?.phone,
    email: params?.email,
    status: params?.status,
    actorType: params?.actorType,
    partyType: params?.partyType,
    partyId: params?.partyId,
    orgId: params?.orgId,
    orgIds: params?.orgIds?.join(','),
    excludeOrgId: params?.excludeOrgId,
  };
}

function toCreateCommand(data: IdentityUserVO): CreateUserCommand {
  return {
    username: data.username,
    password: data.password,
    nickname: data.nickname,
    actorType: data.actorType,
    partyType: data.partyType,
    partyId: data.partyId,
    email: data.email,
    phone: data.phone,
    avatar: data.avatar,
    status: data.status,
    remark: data.remark,
  };
}

function toUpdateCommand(data: IdentityUserVO): UpdateUserCommand {
  return {
    userId: data.userId,
    nickname: data.nickname,
    partyType: data.partyType,
    partyId: data.partyId,
    email: data.email,
    phone: data.phone,
    avatar: data.avatar,
    status: data.status,
    remark: data.remark,
  };
}

function toPageResult<T>(data?: BackendPageResult<T>, params?: UserQuery): PageResult<T> {
  const list = data?.records || data?.list || [];
  return {
    list,
    total: toFiniteNumber(data?.total, list.length),
    pageNum: toFiniteNumber(data?.current ?? data?.page ?? data?.pageNum, params?.pageNum ?? 1),
    pageSize: toFiniteNumber(data?.size ?? data?.pageSize, params?.pageSize ?? 10),
  };
}

function toFiniteNumber(value: number | string | undefined, fallback: number): number {
  const numberValue = Number(value ?? fallback);
  return Number.isFinite(numberValue) ? numberValue : fallback;
}
