// Name for created resources
appName = 'maker-chat-gui'
artifactId = 'maker-chat-gui'


// Deploy params
rdProjectDeployment="sy-endt-makerchatint-r"
qcProjectDeployment="sy-endt-makerchatint-q"

rdRouteHostname="maker-chat-sy-endt-makerchatint-r.apps.ocp4q.bbh.com"
qcRouteHostname="maker-chat-sy-endt-makerchatint-q.apps.ocp4q.bbh.com"
prodRouteHostname="maker-chat-sy-endt-makerchatint-p.apps.ocp4p.bbh.com"

healthCheckUrl="/$appName/actuator/health"
podMemoryLimit='1024Mi'

// Image urls
qcDockerRepoPush='qclnexusrp.testbbh.com:6054/maker-chat-gui'
qcDockerRepoPull=qcDockerRepoPush//.replaceFirst(':44..',':4440')

prodDockerRepoPush='njlnexusrp.bbh.com:6054/maker-chat-gui'
prodDockerRepoPull=prodDockerRepoPush