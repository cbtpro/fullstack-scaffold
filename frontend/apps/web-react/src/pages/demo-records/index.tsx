import { useEffect, useState } from 'react';
import { Table } from 'antd';
import { fs } from '@/request';
import { getDemoRecords, type DemoRecordsPage } from './contract.generated';

export default function DemoRecordsPage() {
  const [page, setPage] = useState(1);
  const [result, setResult] = useState<DemoRecordsPage>();
  const [loading, setLoading] = useState(true);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let current = true;
    setLoading(true);
    setFailed(false);
    void getDemoRecords(fs, { page, size: 10 })
      .then((data) => {
        if (current) setResult(data);
      })
      .catch(() => {
        if (current) setFailed(true);
      })
      .finally(() => {
        if (current) setLoading(false);
      });
    return () => {
      current = false;
    };
  }, [page]);

  return (
    <>
      <h1>接入示例：记录列表</h1>
      {failed && <p role="alert">加载失败，请确认示例服务已启用且账号拥有查询权限。</p>}
      <Table
        rowKey="id"
        loading={loading}
        dataSource={failed ? [] : (result?.list ?? [])}
        columns={[
          { title: 'ID', dataIndex: 'id' },
          { title: '名称', dataIndex: 'name' },
        ]}
        pagination={{
          current: page,
          pageSize: 10,
          total: result?.total ?? 0,
          showSizeChanger: false,
          onChange: setPage,
        }}
      />
    </>
  );
}
