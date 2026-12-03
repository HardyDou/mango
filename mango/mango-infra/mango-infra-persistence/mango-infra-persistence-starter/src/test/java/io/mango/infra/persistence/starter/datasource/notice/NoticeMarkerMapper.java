package io.mango.infra.persistence.starter.datasource.notice;

import io.mango.infra.persistence.starter.datasource.MarkerEntity;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import org.apache.ibatis.annotations.Mapper;

/** 第二个模块库（notice）的 mapper。 */
@Mapper
public interface NoticeMarkerMapper extends BaseMapper<MarkerEntity> {
}
