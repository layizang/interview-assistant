package com.interview.service;

import com.interview.dto.UserAiProfileSaveRequest;
import com.interview.vo.UserAiProfileVo;

public interface ProfileService {
    UserAiProfileVo getAiFile();

    UserAiProfileVo setFile(UserAiProfileSaveRequest req);
}
