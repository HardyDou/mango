package io.mango.infra.persistence.starter.datasource;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("mds_marker")
public class MarkerEntity {

    @TableId
    private Long id;

    private String name;

    public MarkerEntity() {
    }

    public MarkerEntity(Long id, String name) {
        this.id = id;
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
