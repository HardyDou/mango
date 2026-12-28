import { describe, expect, it, vi } from 'vitest';
import type { HttpClient, HttpRequest } from '@mango/api-schema';
import { createFileApi } from '../file';

function createStubClient() {
  const requests: HttpRequest[] = [];
  const request = vi.fn(async (input: HttpRequest) => {
    requests.push(input);
    if (input.url === '/file-preview/files/preview-progress') {
      return { fileId: 1001, status: 'QUEUED', message: '排队中', queueAhead: 2, previewFileId: null };
    }
    return new Blob(['%PDF-1.7'], { type: 'application/pdf' });
  });
  const client = { request } as unknown as HttpClient;
  return { client, requests, request };
}

describe('文件预览令牌接口', () => {
  it('previewProgress 用预览令牌查询任务状态并解析排队字段', async () => {
    const { client, requests } = createStubClient();
    const api = createFileApi(client);
    const controller = new AbortController();
    const task = await api.previewProgress('tk-1', { signal: controller.signal });

    expect(requests[0]).toMatchObject({
      method: 'GET',
      url: '/file-preview/files/preview-progress',
      query: { token: 'tk-1' },
      signal: controller.signal,
    });
    expect(task).toEqual({
      fileId: '1001',
      status: 'QUEUED',
      message: '排队中',
      progress: undefined,
      queueAhead: 2,
      previewFileId: undefined,
    });
  });

  it('previewContentByToken 与 previewArtifact 以二进制读取预览内容', async () => {
    const { client, requests } = createStubClient();
    const api = createFileApi(client);
    const controller = new AbortController();

    const content = await api.previewContentByToken('tk-1', { signal: controller.signal });
    const artifact = await api.previewArtifact('tk-2');

    expect(requests[0]).toMatchObject({
      method: 'GET',
      url: '/file-preview/files/preview-content',
      query: { token: 'tk-1' },
      responseType: 'blob',
      signal: controller.signal,
    });
    expect(requests[1]).toMatchObject({
      method: 'GET',
      url: '/file-preview/files/preview-artifact',
      query: { token: 'tk-2' },
      responseType: 'blob',
    });
    expect(content.data.type).toContain('application/pdf');
    expect(artifact.data.type).toContain('application/pdf');
  });
});
