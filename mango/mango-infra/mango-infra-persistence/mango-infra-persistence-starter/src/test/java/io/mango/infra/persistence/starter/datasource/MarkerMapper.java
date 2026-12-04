package io.mango.infra.persistence.starter.datasource;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 测试用 mapper：包名没有映射到独立库，应保持 MyBatis 原生工厂（默认库）。
 */
@Mapper
public interface MarkerMapper extends BaseMapper<MarkerEntity> {
}
