module.exports = {
    adminAuth: {
        type: "credentials",
        users: [{
            username: "admin",
            // password: "$2b$08$wuAqPiKJlVN27eF5qCKsIenEFjLCQaJRU/fLbUCYVX8i6iX3G0Sm2",
            password: "$2b$08$3b.1HUz / pQVl5ElDE5paQ.XlBElx.693BVLPt7lOxkupaoLLgZvwK",
            // 비밀번호: iotlab2024!
            // 생성: node -e "require('bcryptjs').hash('iotlab2024!',8).then(h=>console.log(h))"
            permissions: "*"
        }]
    },
    uiPort: process.env.PORT || 1880,
    diagnostics: { enabled: true, ui: true },
    logging: {
        console: { level: "info", metrics: false, audit: false }
    }
};