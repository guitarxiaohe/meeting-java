package com.xiaohe.wx.mapper;

import com.xiaohe.wx.domain.UuidWx;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface UuidWxMapper {

    UuidWx selectById(Long id);

    UuidWx selectByUuid(String uuid);

    List<UuidWx> selectList(UuidWx uuidWx);

    int insert(UuidWx uuidWx);

    int update(UuidWx uuidWx);

    int deleteById(Long id);

    int deleteByUuid(String uuid);
}
