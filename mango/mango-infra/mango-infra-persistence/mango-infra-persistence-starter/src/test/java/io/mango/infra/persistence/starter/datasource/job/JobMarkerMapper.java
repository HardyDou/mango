package io.mango.infra.persistence.starter.datasource.job;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.mango.infra.persistence.starter.datasource.MarkerEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 测试用 mapper：包名被声明为 job 库的归属包，应被换成按调用选库的工厂。
 */
@Mapper
public interface JobMarkerMapper extends BaseMapper<MarkerEntity> {
}
