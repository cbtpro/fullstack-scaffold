package com.scaffold.dictionary.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.scaffold.dictionary.entity.DictItem;
import org.apache.ibatis.annotations.Mapper;

/**
 * 字典项 Mapper。MyBatis-Plus 自动提供基础 CRUD。
 */
@Mapper
public interface DictItemMapper extends BaseMapper<DictItem> {
}
