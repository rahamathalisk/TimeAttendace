package com.attendance.security;

import com.attendance.entity.TAAppReg;
import com.attendance.repository.TAAppRegRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    @Autowired
    private TAAppRegRepository appRegRepository;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        TAAppReg appReg = appRegRepository.findByUserId(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with userId: " + username));

        return new UserPrincipal(
                appReg.getUserId(),
                appReg.getEmpNo(),
                appReg.getName(),
                appReg.getPassword(),
                appReg.getUserRole(),
                appReg.getStatus()
        );
    }
}
