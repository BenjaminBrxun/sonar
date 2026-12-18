import vikeReact from 'vike-react/config'

export default {
    ssr: false,
    prerender: true,
    redirects: {
        '/': '/list',
    },
    extends: [vikeReact]
}