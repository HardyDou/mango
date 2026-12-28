import { beforeEach, describe, expect, it, vi } from 'vitest';
import { del, get, post } from '@mango/common/utils/request';
import { orgApi } from '../org';
import { roleApi } from '../role';
import { attendanceApi, userApi } from '../user';

vi.mock('@mango/common/utils/request', () => ({
  del: vi.fn(),
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
}));

describe('user management API contracts', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('maps organization scope and candidate exclusion to identity paging parameters', async () => {
    vi.mocked(get).mockResolvedValue({ records: [], total: 0, current: 1, size: 50 });

    await userApi.page({
      pageNum: 1,
      pageSize: 50,
      keyword: 'candidate@example.com',
      orgIds: ['100', '101'],
      excludeOrgId: '101',
    });

    expect(get).toHaveBeenCalledWith('/identity/users/page', {
      params: expect.objectContaining({
        page: 1,
        size: 50,
        keyword: 'candidate@example.com',
        orgIds: '100,101',
        excludeOrgId: '101',
      }),
    });
  });

  it('uses the organization composite command when creating a member account', async () => {
    vi.mocked(post).mockResolvedValue('1001');
    const command = {
      orgId: '101',
      username: 'new-user',
      nickname: 'New User',
      primaryFlag: true,
      leaderFlag: false,
    };

    await orgApi.createMemberAccount(command);

    expect(post).toHaveBeenCalledWith('/org/member-accounts', command);
  });

  it('checks account availability and restores through explicit lifecycle endpoints', async () => {
    vi.mocked(get).mockResolvedValue({ status: 'RECOVERABLE' });
    vi.mocked(post).mockResolvedValue('1001');
    const restoreCommand = { orgId: '101', username: 'former-user' };

    await userApi.accountAvailability('former-user');
    await orgApi.restoreMemberAccount(restoreCommand);

    expect(get).toHaveBeenCalledWith('/identity/users/account-availability', {
      params: { username: 'former-user' },
    });
    expect(post).toHaveBeenCalledWith('/org/member-accounts/restore', restoreCommand);
  });

  it('loads organization scope and direct roles through bounded batch endpoints', async () => {
    vi.mocked(get).mockResolvedValue(['100', '101']);
    vi.mocked(post).mockResolvedValue([]);

    await orgApi.memberScope('100');
    await roleApi.getSubjectRolesBatch(['2001', '2002']);

    expect(get).toHaveBeenCalledWith('/org/member-scope', { params: { orgId: '100' } });
    expect(post).toHaveBeenCalledWith('/authorization/roles/subjects/batch', {
      subjectIds: ['2001', '2002'],
    });
  });

  it('loads and maintains user attendance through batch and history endpoints', async () => {
    vi.mocked(post).mockResolvedValueOnce([{ userId: '1001', attendanceStatus: 'LEAVE' }]);
    vi.mocked(get).mockResolvedValueOnce([{ id: '9', attendanceStatus: 'LEAVE' }]);
    vi.mocked(post).mockResolvedValueOnce('9');
    vi.mocked(del).mockResolvedValue(true);

    await attendanceApi.currentBatch(['1001', '1002']);
    await attendanceApi.list('1001');
    await attendanceApi.save({
      userId: '1001',
      attendanceStatus: 'LEAVE',
      effectiveFrom: '2026-12-21 09:00:00',
      effectiveTo: '2026-12-21 18:00:00',
      remark: '事假',
    });
    await attendanceApi.remove('9');

    expect(post).toHaveBeenNthCalledWith(1, '/identity/user-attendances/current-batch', {
      userIds: ['1001', '1002'],
    });
    expect(get).toHaveBeenCalledWith('/identity/user-attendances/list', { params: { userId: '1001' } });
    expect(post).toHaveBeenNthCalledWith(2, '/identity/user-attendances/save', {
      userId: '1001',
      attendanceStatus: 'LEAVE',
      effectiveFrom: '2026-12-21 09:00:00',
      effectiveTo: '2026-12-21 18:00:00',
      remark: '事假',
    });
    expect(del).toHaveBeenCalledWith('/identity/user-attendances/delete', { params: { id: '9' } });
  });

  it('supports self clock and daily attendance log endpoints', async () => {
    vi.mocked(post).mockResolvedValue({ userId: '1', attendanceStatus: 'ON_DUTY' });
    vi.mocked(get).mockResolvedValue({ date: '2026-12-22', items: [] });

    await attendanceApi.clockIn();
    await attendanceApi.clockOut();
    await attendanceApi.myCurrent();
    await attendanceApi.myDaily('2026-12-22');
    await attendanceApi.daily('2026-12-22');

    expect(post).toHaveBeenNthCalledWith(1, '/identity/user-attendances/clock-in');
    expect(post).toHaveBeenNthCalledWith(2, '/identity/user-attendances/clock-out');
    expect(get).toHaveBeenNthCalledWith(1, '/identity/user-attendances/my-current');
    expect(get).toHaveBeenNthCalledWith(2, '/identity/user-attendances/my-daily', {
      params: { date: '2026-12-22' },
    });
    expect(get).toHaveBeenNthCalledWith(3, '/identity/user-attendances/daily', {
      params: { date: '2026-12-22' },
    });
  });

  it('previews and executes a selected-member batch role assignment', async () => {
    vi.mocked(post).mockResolvedValue({
      roleId: '3001',
      roleCode: 'ROLE_REVIEWER',
      roleName: '审核员',
      targetScope: 'SUBJECT_IDS',
      targetCount: 2,
      members: [],
    });

    const command = {
      roleCode: 'ROLE_REVIEWER',
      targetScope: 'SUBJECT_IDS' as const,
      subjectIds: ['2001', '2002'],
    };
    await roleApi.previewBatchRoleAssignment(command);
    await roleApi.assignBatchRole(command);
    await roleApi.unassignBatchRole(command);

    expect(post).toHaveBeenNthCalledWith(1, '/authorization/roles/batch/preview', command);
    expect(post).toHaveBeenNthCalledWith(2, '/authorization/roles/batch/assign', command);
    expect(post).toHaveBeenNthCalledWith(3, '/authorization/roles/batch/unassign', command);
  });
});
